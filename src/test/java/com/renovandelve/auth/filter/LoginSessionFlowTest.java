package com.renovandelve.auth.filter;

import com.renovandelve.auth.handler.LoginAttemptService;
import com.renovandelve.auth.handler.LoginSuccessHandler;
import com.renovandelve.auth.service.redis.LoginSessionService;
import com.renovandelve.auth.service.redis.SecurityTokenService;
import com.renovandelve.auth.util.JwtUtil;
import com.renovandelve.auth.util.RefreshCookieFactory;
import com.renovandelve.auth.util.TokenClaims;
import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.member.repository.MemberRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 로그인 세션과 로그인 상태 유지: 로그인 때 세션을 열고, 재발급은 세션을 이어받으며,
 * 다른 기기의 로그인으로 끝난 세션은 이유와 함께 거부한다.
 */
class LoginSessionFlowTest {

    private final JwtUtil jwtUtil = new JwtUtil();
    private final SecurityTokenService securityTokenService = mock(SecurityTokenService.class);
    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final LoginSessionService loginSessionService = mock(LoginSessionService.class);
    private final RefreshCookieFactory cookieFactory = new RefreshCookieFactory(false);
    private RefreshTokenFilter refreshFilter;
    private LoginSuccessHandler loginSuccessHandler;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(jwtUtil, "key", "login-session-test-secret-key-0123456789abcdef");
        MemberEntity member = MemberEntity.builder().memberId(7L).loginId("hero01").nickname("용사").build();
        when(memberRepository.findByLoginId("hero01")).thenReturn(Optional.of(member)); // 로그인
        when(memberRepository.findById(7L)).thenReturn(Optional.of(member)); // 재발급
        refreshFilter = new RefreshTokenFilter("/api/auth/refresh", jwtUtil, securityTokenService,
                memberRepository, cookieFactory, loginSessionService);
        loginSuccessHandler = new LoginSuccessHandler(jwtUtil, securityTokenService, memberRepository,
                mock(LoginAttemptService.class), cookieFactory, loginSessionService);
    }

    @Test
    @DisplayName("로그인하면 새 세션을 열고 그 세션 ID를 토큰에 싣는다")
    void loginStartsSession() throws Exception {
        when(loginSessionService.start(eq("hero01"), any(Duration.class))).thenReturn("sid-new");

        MockHttpServletResponse response = login(false);

        String body = response.getContentAsString();
        String accessToken = body.replaceAll("(?s).*\"accessToken\":\"([^\"]+)\".*", "$1");
        assertThat(TokenClaims.sessionId(jwtUtil.validateToken(accessToken))).isEqualTo("sid-new");
    }

    @Test
    @DisplayName("로그인 상태 유지를 고르지 않으면 쿠키는 브라우저를 닫으면 사라진다 (Max-Age 없음)")
    void withoutRememberMeCookieIsSessionOnly() throws Exception {
        when(loginSessionService.start(eq("hero01"), any(Duration.class))).thenReturn("sid-new");

        String cookie = refreshCookieHeader(login(false));

        assertThat(cookie).doesNotContain("Max-Age").doesNotContain("Expires");
        verify(loginSessionService).start("hero01", Duration.ofMinutes(LoginSuccessHandler.REFRESH_TOKEN_MINUTES));
    }

    @Test
    @DisplayName("로그인 상태 유지를 고르면 쿠키와 세션이 14일 유지된다")
    void rememberMeKeepsCookieFor14Days() throws Exception {
        when(loginSessionService.start(eq("hero01"), any(Duration.class))).thenReturn("sid-new");

        String cookie = refreshCookieHeader(login(true));

        assertThat(cookie).contains("Max-Age=" + Duration.ofDays(14).toSeconds());
        verify(loginSessionService).start("hero01", Duration.ofDays(14));
        verify(securityTokenService).saveRefreshToken(eq("hero01"), anyString(), eq(Duration.ofDays(14).toMinutes()));
    }

    @Test
    @DisplayName("다른 기기에서 로그인해 세션이 바뀌었으면 재발급하지 않고 SESSION_REPLACED로 알린다")
    void replacedSessionCannotRefresh() throws Exception {
        String token = refreshToken("sid-old", false, 60);
        when(loginSessionService.check("hero01", "sid-old")).thenReturn(LoginSessionService.Check.REPLACED);

        MockHttpServletResponse response = refresh(token);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("SESSION_REPLACED");
        verify(loginSessionService, never()).start(anyString(), any());
    }

    @Test
    @DisplayName("재발급은 세션 ID를 이어받는다 (같은 기기의 여러 탭은 한 세션)")
    void refreshKeepsSession() throws Exception {
        String token = refreshToken("sid-1", false, 60 * 24);
        when(loginSessionService.check("hero01", "sid-1")).thenReturn(LoginSessionService.Check.CURRENT);

        MockHttpServletResponse response = refresh(token);

        assertThat(response.getStatus()).isEqualTo(200);
        String accessToken = response.getContentAsString().replaceAll("(?s).*\"accessToken\":\"([^\"]+)\".*", "$1");
        assertThat(TokenClaims.sessionId(jwtUtil.validateToken(accessToken))).isEqualTo("sid-1");
        verify(loginSessionService, never()).start(anyString(), any());
        // 수명이 절반 넘게 남았으면 RefreshToken은 그대로 둔다
        verify(securityTokenService, never()).saveRefreshToken(anyString(), anyString(), anyLong());
    }

    @Test
    @DisplayName("로그인 상태 유지 세션은 수명이 절반 아래로 남으면 14일 쿠키로 다시 발급한다")
    void rememberedSessionSlidesWithPersistentCookie() throws Exception {
        String token = refreshToken("sid-1", true, 60 * 24 * 3);   // 14일 중 3일 남음
        when(loginSessionService.check("hero01", "sid-1")).thenReturn(LoginSessionService.Check.CURRENT);

        MockHttpServletResponse response = refresh(token);

        String cookie = refreshCookieHeader(response);
        assertThat(cookie).contains("Max-Age=" + Duration.ofDays(14).toSeconds());
        verify(loginSessionService).extend("hero01", "sid-1", Duration.ofDays(14));
        String newRefresh = cookie.substring(cookie.indexOf('=') + 1, cookie.indexOf(';'));
        Map<String, Object> claims = jwtUtil.validateToken(newRefresh);
        assertThat(TokenClaims.remember(claims)).isTrue();
        assertThat(TokenClaims.sessionId(claims)).isEqualTo("sid-1");
    }

    @Test
    @DisplayName("세션 ID가 없는 이전 RefreshToken도 서버 보관분과 같으면 세션을 새로 열어 이어 준다 (배포 직후)")
    void legacyRefreshTokenOpensSession() throws Exception {
        String token = refreshToken(null, false, 60 * 24);
        when(loginSessionService.check("hero01", null)).thenReturn(LoginSessionService.Check.MISSING);
        when(loginSessionService.start(eq("hero01"), any(Duration.class))).thenReturn("sid-new");

        MockHttpServletResponse response = refresh(token);

        assertThat(response.getStatus()).isEqualTo(200);
        String newRefresh = refreshCookieHeader(response);
        assertThat(newRefresh).isNotNull();
        assertThat(TokenClaims.sessionId(jwtUtil.validateToken(
                newRefresh.substring(newRefresh.indexOf('=') + 1, newRefresh.indexOf(';'))))).isEqualTo("sid-new");
    }

    @Test
    @DisplayName("재발급은 토큰의 회원 PK로 회원을 찾는다")
    void refreshFindsMemberById() throws Exception {
        String token = refreshToken("sid-1", false, 60 * 24);
        when(loginSessionService.check("hero01", "sid-1")).thenReturn(LoginSessionService.Check.CURRENT);

        assertThat(refresh(token).getStatus()).isEqualTo(200);

        verify(memberRepository).findById(7L);
        verify(memberRepository, never()).findByLoginId(anyString());
    }

    // 헬퍼 메서드

    private String refreshToken(String sessionId, boolean remember, long minutes) {
        Map<String, Object> claims = sessionId == null
                ? Map.of(TokenClaims.MEMBER_ID, 7L, TokenClaims.LOGIN_ID, "hero01", TokenClaims.ROLE, "USER",
                        TokenClaims.TYPE, TokenClaims.TYPE_REFRESH)
                : TokenClaims.refresh(7L, "hero01", "USER", sessionId, remember);
        String token = jwtUtil.generateToken(claims, minutes);
        when(securityTokenService.getRefreshToken("hero01")).thenReturn(token);
        return token;
    }

    private MockHttpServletResponse refresh(String refreshToken) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/refresh");
        request.setContent("{}".getBytes());
        request.setCookies(new Cookie(RefreshCookieFactory.NAME, refreshToken));
        MockHttpServletResponse response = new MockHttpServletResponse();
        refreshFilter.doFilter(request, response, mock(FilterChain.class));
        return response;
    }

    private MockHttpServletResponse login(Object rememberMe) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setAttribute(ApiLoginFilter.REMEMBER_ME_ATTRIBUTE, rememberMe);
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("hero01");
        loginSuccessHandler.onAuthenticationSuccess(request, response, authentication);
        return response;
    }

    private String refreshCookieHeader(MockHttpServletResponse response) {
        return response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(value -> value.startsWith(RefreshCookieFactory.NAME + "=") && value.contains("Path=/api/auth"))
                .findFirst().orElse(null);
    }
}
