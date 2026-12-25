package com.renovandelve.architecture;

import jakarta.servlet.http.HttpServletRequest;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 리뷰에서 정한 코딩 규칙을 테스트로 고정한다. 규칙을 어기면 빌드가 실패한다.
 * (계층 의존 방향과 엔티티 생성 규칙은 {@link LayerDependencyTest})
 */
@AnalyzeClasses(packages = "com.renovandelve", importOptions = ImportOption.DoNotIncludeTests.class)
class CodingConventionTest {

    /**
     * 데이터 접근은 JPA로 한다. {@code JdbcTemplate}은 Spring AI가 관리하는 테이블(vector_store, spring_ai_chat_memory)에만 쓴다.
     */
    @ArchTest
    static final ArchRule jdbcTemplateOnlyForSpringAiTables = noClasses()
            .that().doNotHaveFullyQualifiedName("com.renovandelve.ai.service.GameDataEtlService")
            .and().doNotHaveFullyQualifiedName("com.renovandelve.member.service.PersonalDataService")
            .should().dependOnClassesThat().areAssignableTo(JdbcTemplate.class)
            .because("도메인 테이블은 JPA(필요하면 JPQL)로만 다룬다");

    /**
     * 사용자 요청 때문에 나는 오류는 {@code BusinessException(ErrorCode)}로 던진다.
     * {@code IllegalStateException}은 데이터·설정이 깨진 경우(500)에만 쓴다.
     */
    @ArchTest
    static final ArchRule businessErrorsUseErrorCode = noClasses()
            .that().resideInAnyPackage("..service..", "..domain..", "..engine..")
            .should().callConstructor(IllegalArgumentException.class, String.class)
            .orShould().callConstructor(NoSuchElementException.class, String.class)
            .because("비즈니스 오류는 BusinessException과 ErrorCode로 던진다 (JDK 예외는 500이 된다)");

    /** DTO는 값만 담는다: 엔티티를 모르고, 변환은 매퍼가 한다 */
    @ArchTest
    static final ArchRule dtosDoNotKnowEntities = noClasses().that().resideInAPackage("..dto..")
            .should().dependOnClassesThat().areAnnotatedWith(Entity.class)
            .because("엔티티 -> DTO 변환은 MapStruct 매퍼가 한다");

    /** DTO에 정적 변환·생성 메서드를 두지 않는다 (예외: 스프링 Page 포장, 팀 원본 AsyncStageResponseDTO) */
    @ArchTest
    static final ArchRule dtosHaveNoStaticMethods = noMethods()
            .that().areDeclaredInClassesThat().resideInAPackage("..dto..")
            .and().areDeclaredInClassesThat(notAllowedToHaveFactories())
            .and().areStatic().and().doNotHaveName("values").and().doNotHaveName("valueOf")
            .and().doNotHaveName("builder") // Lombok @Builder
            .should().bePublic()
            .allowEmptyShould(true) // 지금은 해당하는 메서드가 하나도 없다
            .because("DTO는 값만 담는다. 변환은 매퍼, 조립은 서비스가 한다");

    /** 여러 열을 고르는 쿼리는 인터페이스 프로젝션으로 받는다. Object[]는 위치와 캐스팅으로 꺼내야 해서 열 순서가 바뀌어도 컴파일러가 못 잡는다 */
    @Test
    @DisplayName("저장소 메서드는 Object[]를 돌려주지 않는다")
    void repositoriesDoNotReturnObjectArrays() {
        List<String> offenders = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.renovandelve").stream()
                .filter(c -> c.getPackageName().endsWith(".repository") && c.isInterface())
                .flatMap(c -> Arrays.stream(c.reflect().getDeclaredMethods()))
                .filter(m -> m.getGenericReturnType().getTypeName().contains("Object[]"))
                .map(m -> m.getDeclaringClass().getSimpleName() + "." + m.getName())
                .toList();
        assertThat(offenders).as("Object[] 대신 인터페이스 프로젝션을 쓴다").isEmpty();
    }

    private static final Path MAIN = Path.of("src/main/java/com/renovandelve");
    /** 클래스 본문 바로 아래(들여쓰기 4칸)의 메서드·생성자 선언 */
    private static final Pattern METHOD = Pattern.compile("^ {4}(?! )(?!.*\\b(?:record|class) )(?:public |protected |private )?(?:static )?(?:final )?(?:<[^>]+> )?[\\w<>\\[\\], .?]*\\w+\\s*\\([^;]*$");
    /** 클래스 본문 바로 아래의 인스턴스 필드 선언 */
    private static final Pattern FIELD = Pattern.compile("^ {4}(?:public |protected |private )(?!static)(?:final )?[\\w<>\\[\\], .?]+ \\w+( =[^(]*.*)?;.*$");

    @Test
    @DisplayName("엔티티는 필드(컬럼, FK)를 모두 위에 두고 메서드를 아래에 둔다")
    void entityFieldsComeBeforeMethods() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(MAIN)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                if (lines.stream().noneMatch(l -> l.startsWith("@Entity"))) continue;
                boolean methodSeen = false;
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    String trimmed = line.trim();
                    if (trimmed.startsWith("*") || trimmed.startsWith("/") || trimmed.startsWith("@")) continue;
                    if (!methodSeen && METHOD.matcher(line).matches() && !line.contains(" = ")) methodSeen = true;
                    else if (methodSeen && FIELD.matcher(line).matches()) {
                        violations.add(MAIN.relativize(file) + ":" + (i + 1) + "  " + trimmed);
                    }
                }
            }
        }
        assertThat(violations).as("메서드 아래에 있는 필드").isEmpty();
    }

    /** 인코딩을 풀지 않은 경로로 판단하면 필터와 컨트롤러가 서로 다른 경로를 보게 된다. 경로는 RequestPath로 읽는다. */
    @ArchTest
    static final ArchRule requestPathIsDecoded = noClasses()
            .should().callMethod(HttpServletRequest.class, "getRequestURI")
            .orShould().callMethod(HttpServletRequest.class, "getRequestURL")
            .because("경로 비교는 인코딩을 푼 RequestPath.of(request)로 한다");

    /** 테스트 소스 */
    private static final Path TEST = Path.of("src/test/java/com/renovandelve");
    /** 본문에서 패키지 경로를 붙여 쓴 타입 (예: java.util.List, com.renovandelve.game.engine.Faction) */
    private static final Pattern QUALIFIED_TYPE = Pattern.compile("(?<![\\w.])(?:java|javax|jakarta|org|com)\\.(?:[a-z]\\w*\\.)+[A-Z]\\w*");
    /** 문자열 리터럴. JPQL의 enum 상수처럼 경로를 꼭 써야 하는 곳이 문자열 안에 있다 */
    private static final Pattern STRING_LITERAL = Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"");

    @Test
    @DisplayName("타입은 import하고 본문에서는 이름만 쓴다 (이름이 같은 다른 타입을 이미 import한 경우만 경로를 쓴다)")
    void typesAreImportedNotQualified() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path root : List.of(MAIN, TEST)) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                    List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                    List<String> imports = lines.stream().filter(l -> l.startsWith("import ") && !l.startsWith("import static "))
                            .map(l -> l.substring("import ".length(), l.length() - 1).trim()).toList();
                    for (int i = 0; i < lines.size(); i++) {
                        String trimmed = lines.get(i).trim();
                        if (trimmed.startsWith("import ") || trimmed.startsWith("package ")
                                || trimmed.startsWith("*") || trimmed.startsWith("/")) continue;
                        String code = STRING_LITERAL.matcher(trimmed).replaceAll("\"\"");
                        int comment = code.indexOf("//");
                        if (comment >= 0) code = code.substring(0, comment);
                        boolean qualifiedWithoutReason = QUALIFIED_TYPE.matcher(code).results()
                                .map(m -> m.group())
                                .anyMatch(fq -> imports.stream().noneMatch(imp -> !imp.equals(fq) && simpleName(imp).equals(simpleName(fq))));
                        if (qualifiedWithoutReason) {
                            violations.add(root.relativize(file) + ":" + (i + 1) + "  " + trimmed);
                        }
                    }
                }
            }
        }
        assertThat(violations).as("경로를 붙여 쓴 타입").isEmpty();
    }

    /** 등호나 하이픈을 길게 이어 꾸민 주석. 구역 이름만 적는다 (예: // 전투) */
    private static final Pattern DECORATED_COMMENT = Pattern.compile("^\\s*(?://|/\\*|\\*).*(?:={3,}|-{4,}|─{3,})");
    /** enum 선언 */
    private static final Pattern ENUM = Pattern.compile("\\benum (\\w+)");
    /** 테스트 파일에서 헬퍼 메서드가 시작되는 곳 */
    private static final String HELPER_COMMENT = "    // 헬퍼 메서드";

    @Test
    @DisplayName("주석에 구분선을 그리지 않는다")
    void commentsHaveNoDividers() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : sources(MAIN, TEST)) {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                if (DECORATED_COMMENT.matcher(lines.get(i)).find()) {
                    violations.add(file.getFileName() + ":" + (i + 1) + "  " + lines.get(i).trim());
                }
            }
        }
        assertThat(violations).as("구분선 주석").isEmpty();
    }

    @Test
    @DisplayName("enum의 생성자는 롬복으로 만든다")
    void enumConstructorsUseLombok() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : sources(MAIN, TEST)) {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            List<String> enums = lines.stream().map(ENUM::matcher).filter(Matcher::find).map(m -> m.group(1)).toList();
            for (int i = 0; i < lines.size(); i++) {
                String trimmed = lines.get(i).trim();
                if (enums.stream().anyMatch(name -> trimmed.startsWith(name + "("))) {
                    violations.add(file.getFileName() + ":" + (i + 1) + "  " + trimmed);
                }
            }
        }
        assertThat(violations).as("직접 쓴 enum 생성자 (@RequiredArgsConstructor를 쓴다)").isEmpty();
    }

    @Test
    @DisplayName("엔티티의 생성자는 롬복으로 만들고 밖에서 부르지 못하게 한다")
    void entityConstructorsUseLombok() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : sources(MAIN)) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            if (!source.contains("\n@Entity")) continue;
            if (!source.contains("@NoArgsConstructor(access = AccessLevel.PROTECTED)")
                    || !source.contains("@AllArgsConstructor(access = AccessLevel.PRIVATE)")) {
                violations.add(file.getFileName().toString());
            }
        }
        assertThat(violations).as("롬복 생성자가 없는 엔티티").isEmpty();
    }

    @Test
    @DisplayName("테스트의 헬퍼 메서드는 '// 헬퍼 메서드' 아래, 파일의 가장 아래에 모은다")
    void testHelpersComeLast() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : sources(TEST)) {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.stream().noneMatch(l -> l.trim().startsWith("@Test"))) continue;
            boolean helperSection = false;
            boolean annotated = false; // @Test, @BeforeEach처럼 JUnit이나 스프링이 부르는 메서드는 헬퍼가 아니다
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.equals(HELPER_COMMENT)) helperSection = true;
                if (line.startsWith("    @")) annotated = true;
                if (METHOD.matcher(line).matches() && !line.contains(" = ") && !line.startsWith("    @")) {
                    if (annotated == helperSection) violations.add(file.getFileName() + ":" + (i + 1) + "  " + line.trim());
                }
                if (line.equals("    }") || line.endsWith(";")) annotated = false;
            }
        }
        assertThat(violations).as("자리가 잘못된 메서드").isEmpty();
    }

    // 헬퍼 메서드

    private static DescribedPredicate<JavaClass> notAllowedToHaveFactories() {
        return new DescribedPredicate<>("not PageResponse / AsyncStageResponseDTO") {
            @Override
            public boolean test(JavaClass c) {
                return !c.getSimpleName().equals("PageResponse") && !c.getSimpleName().equals("AsyncStageResponseDTO");
            }
        };
    }

    /** 폴더 아래의 자바 파일 */
    private static List<Path> sources(Path... roots) throws IOException {
        List<Path> result = new ArrayList<>();
        for (Path root : roots) {
            try (Stream<Path> files = Files.walk(root)) {
                files.filter(p -> p.toString().endsWith(".java")).forEach(result::add);
            }
        }
        return result;
    }

    /** 패키지 경로를 뗀 타입 이름 */
    private static String simpleName(String qualified) {
        return qualified.substring(qualified.lastIndexOf('.') + 1);
    }
}
