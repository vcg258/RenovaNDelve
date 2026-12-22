package com.renovandelve.auth.config;

import com.renovandelve.auth.handler.LoginAttemptService;
import com.renovandelve.auth.service.MemberDetailsService;
import com.renovandelve.auth.service.Oauth2UserService;
import com.renovandelve.auth.service.redis.LoginSessionService;
import com.renovandelve.auth.service.redis.SecurityTokenService;
import com.renovandelve.auth.service.redis.TokenRevocationService;
import com.renovandelve.auth.util.JwtUtil;
import com.renovandelve.auth.util.RefreshCookieFactory;
import com.renovandelve.auth.util.TokenClaims;
import com.renovandelve.global.config.CorsConfig;
import com.renovandelve.global.redis.RateLimitService;
import com.renovandelve.member.controller.AdminController;
import com.renovandelve.member.repository.MemberRepository;
import com.renovandelve.member.service.AdminService;
import com.renovandelve.member.service.CurrentMemberService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.renovandelve.game.service.GameAnalyticsService;
import com.renovandelve.member.service.ActivityService;
import java.net.URI;
import java.util.Map;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 보안 규칙을 HTTP 요청으로 확인한다 (실제 SecurityConfig와 토큰 필터, 진짜 JWT).
 * 처음 고친 결함이 "로그인만 하면 관리자 API 호출 가능"이었으므로, 같은 구멍이 다시 생기면 여기서 걸린다.
 */
@WebMvcTest(controllers = AdminController.class)
@Import({SecurityConfig.class, CorsConfig.class, JwtUtil.class, RefreshCookieFactory.class})
@TestPropertySource(properties = {
        "renovaNDelve.jwt.secret=security-http-test-secret-key-0123456789abcdef",
        "renovaNDelve.cors.allowed-origins=http://localhost:5173",
})
class SecurityHttpTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private AdminService adminService;
    @MockitoBean private CurrentMemberService currentMemberService;
    @MockitoBean private MemberDetailsService memberDetailsService;
    @MockitoBean private Oauth2UserService oauth2UserService;
    @MockitoBean private SecurityTokenService securityTokenService;
    @MockitoBean private MemberRepository memberRepository;
    @MockitoBean private LoginAttemptService loginAttemptService;
    @MockitoBean private RateLimitService rateLimitService;
    @MockitoBean private TokenRevocationService tokenRevocationService;
    @MockitoBean private LoginSessionService loginSessionService;
    @MockitoBean private GameAnalyticsService gameAnalyticsService;
    @MockitoBean private ActivityService activityService;

    @BeforeEach
    void currentSession() {
        when(loginSessionService.check(any(), any())).thenReturn(LoginSessionService.Check.CURRENT);
    }

    private String bearer(String role) {
        return "Bearer " + jwtUtil.generateToken(TokenClaims.access(1L, "tester", role, "sid-1"), 5);
    }

    @Test
    @DisplayName("관리자 API: 관리자 토큰이면 200")
    void adminCanCallAdminApi() throws Exception {
        mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("관리자 API: 일반 회원 토큰이면 403")
    void userCannotCallAdminApi() throws Exception {
        mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("관리자 API: 토큰이 없으면 401")
    void anonymousCannotCallAdminApi() throws Exception {
        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("RefreshToken을 Bearer로 넣으면 관리자여도 거부한다")
    void refreshTokenIsNotAnAccessToken() throws Exception {
        String refresh = jwtUtil.generateToken(TokenClaims.refresh(1L, "tester", "ADMIN", "sid-1", false), 5);
        mockMvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + refresh))
                .andExpect(status().isUnauthorized());
    }

    // 위조·만료 토큰은 팀 원본 TokenError 규칙대로 403이다 (프론트는 401·403 모두 재발급을 시도한다)
    @Test
    @DisplayName("다른 키로 서명한 토큰은 거부한다 (403)")
    void foreignSignatureIsRejected() throws Exception {
        JwtUtil other = new JwtUtil();
        ReflectionTestUtils.setField(other, "key", "another-secret-key-0123456789abcdef-another");
        String forged = other.generateToken(TokenClaims.access(1L, "tester", "ADMIN", "sid-1"), 5);
        mockMvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + forged))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("memberId 클레임이 없는 이전 토큰은 만료로 거부해 재발급을 거치게 한다 (403)")
    void tokenWithoutMemberIdIsRejected() throws Exception {
        String legacy = jwtUtil.generateToken(Map.of(
                TokenClaims.LOGIN_ID, "tester", TokenClaims.ROLE, "ADMIN", TokenClaims.TYPE, TokenClaims.TYPE_ACCESS), 5);
        mockMvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + legacy))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("폐기된 토큰(정지·로그아웃 이전 발급)은 만료 전이어도 만료로 거부한다 (403)")
    void revokedTokenIsRejected() throws Exception {
        when(tokenRevocationService.isRevoked(eq("tester"), anyLong())).thenReturn(true);
        mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("다른 기기에서 로그인해 세션이 바뀌었으면 만료 전 토큰이어도 401과 이유를 돌려준다")
    void replacedSessionIsRejected() throws Exception {
        when(loginSessionService.check("tester", "sid-1")).thenReturn(LoginSessionService.Check.REPLACED);
        mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("SESSION_REPLACED"));
    }

    @Test
    @DisplayName("서버에 세션이 없으면(만료, sid 없는 이전 토큰) 만료로 거부해 재발급을 거치게 한다 (403)")
    void missingSessionIsTreatedAsExpired() throws Exception {
        when(loginSessionService.check("tester", "sid-1")).thenReturn(LoginSessionService.Check.MISSING);
        mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("로그인 본문이 JSON이 아니거나 아이디·비밀번호가 없으면 500이 아니라 400, 실패 횟수도 세지 않는다")
    void malformedLoginIsBadRequest() throws Exception {
        for (String body : new String[]{"garbage", "[1,2]", "{}", "{\"loginId\":\"tester\"}", "{\"loginId\":3,\"password\":\"x\"}"}) {
            mockMvc.perform(post("/api/auth/login").contentType("application/json").content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("로그인 요청 형식이 올바르지 않습니다."));
        }
        verify(loginAttemptService, never()).loginFailed(any());
    }

    @Test
    @DisplayName("/api 밖(화면 파일)은 로그인 없이 열린다. 없는 파일이면 401이 아니라 404")
    void pagesOutsideApiArePublic() throws Exception {
        mockMvc.perform(get("/some-page"))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/game/keywords", "/%61pi/game/keywords", "/ap%69/rag", "/%61%70%69/ranking"})
    @DisplayName("경로를 퍼센트 인코딩해도 /api 아래는 로그인이 필요하다")
    void encodedApiPathNeedsLogin(String path) throws Exception {
        mockMvc.perform(get(URI.create(path)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("경로를 퍼센트 인코딩해도 토큰 검사와 권한 검사는 원래 경로와 같다")
    void encodedAdminPathFollowsSameRules() throws Exception {
        URI encoded = URI.create("/%61pi/admin/stats");
        mockMvc.perform(get(encoded)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(encoded).header("Authorization", bearer("USER"))).andExpect(status().isForbidden());
        mockMvc.perform(get(encoded).header("Authorization", bearer("ADMIN"))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/login", "/api/auth/l%6Fgin", "/%61pi/auth/login"})
    @DisplayName("경로를 퍼센트 인코딩해도 로그인 요청 제한에 걸린다")
    void encodedLoginPathIsRateLimited(String path) throws Exception {
        when(rateLimitService.retryAfterSeconds(eq("login"), any(), anyInt(), any())).thenReturn(30L);
        mockMvc.perform(post(URI.create(path)).contentType("application/json")
                        .content("{\"loginId\":\"tester\",\"password\":\"x\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("응답에 콘텐츠 보안 정책(CSP) 헤더가 붙는다")
    void contentSecurityPolicyHeader() throws Exception {
        mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer("ADMIN")))
                .andExpect(header().string("Content-Security-Policy", SecurityConfig.CONTENT_SECURITY_POLICY));
    }
}
