package com.renovandelve.auth.handler;

import com.google.gson.Gson;
import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.member.repository.MemberRepository;
import com.renovandelve.auth.filter.ApiLoginFilter;
import com.renovandelve.auth.service.redis.LoginSessionService;
import com.renovandelve.auth.service.redis.SecurityTokenService;
import com.renovandelve.auth.util.JwtUtil;
import com.renovandelve.auth.util.RefreshCookieFactory;
import com.renovandelve.auth.util.TokenClaims;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
public class LoginSuccessHandler implements AuthenticationSuccessHandler {
    private final JwtUtil jwtUtil;
    private final SecurityTokenService securityTokenService;
    private final MemberRepository memberRepository;
    private final LoginAttemptService loginAttemptService;
    private final RefreshCookieFactory refreshCookieFactory;
    private final LoginSessionService loginSessionService;

    public static final long ACCESS_TOKEN_MINUTES = 30;
    /** 로그인 상태 유지를 고르지 않았을 때의 RefreshToken 수명. 쿠키는 브라우저를 닫으면 사라진다 */
    public static final long REFRESH_TOKEN_MINUTES = 60 * 24;   // 1일
    /** 로그인 상태 유지를 골랐을 때의 RefreshToken·쿠키 수명 */
    public static final long REMEMBER_REFRESH_MINUTES = 60 * 24 * 14;   // 14일

    public LoginSuccessHandler(JwtUtil jwtUtil, SecurityTokenService securityTokenService,
                               MemberRepository memberRepository, LoginAttemptService loginAttemptService,
                               RefreshCookieFactory refreshCookieFactory, LoginSessionService loginSessionService) {
        this.jwtUtil = jwtUtil;
        this.securityTokenService = securityTokenService;
        this.memberRepository = memberRepository;
        this.loginAttemptService = loginAttemptService;
        this.refreshCookieFactory = refreshCookieFactory;
        this.loginSessionService = loginSessionService;
    }

    /**
     * 로그인 상태 유지 여부에 따른 RefreshToken 수명 (분).
     *
     * @param remember 로그인 상태 유지 여부
     * @return 수명 (분)
     */
    public static long refreshMinutes(boolean remember) {
        return remember ? REMEMBER_REFRESH_MINUTES : REFRESH_TOKEN_MINUTES;
    }

    /**
     * 로그인 성공 시 실패 횟수를 지우고, 새 로그인 세션을 연다(이 계정의 다른 기기는 로그아웃된다).
     * AccessToken은 본문으로, RefreshToken은 httpOnly 쿠키로 내려준다.
     * 쿠키는 로그인 상태 유지를 골랐으면 14일, 아니면 브라우저를 닫을 때까지다.
     */
    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        String loginId = authentication.getName();
        log.info("로그인 성공 loginId={}", loginId);

        loginAttemptService.loginSucceeded((String) request.getAttribute(LoginAttemptService.ATTEMPT_KEY_ATTRIBUTE));

        // 경계: 로그인 아이디로 회원을 한 번 찾아 PK를 토큰에 싣는다. 이후 요청은 PK로 찾는다
        MemberEntity member = memberRepository.findByLoginId(loginId)
                .orElseThrow(() -> new IllegalStateException("인증은 통과했는데 회원이 없다. loginId=" + loginId));
        String role = member.getRole().name();
        member.recordLogin();
        memberRepository.save(member);

        boolean remember = Boolean.TRUE.equals(request.getAttribute(ApiLoginFilter.REMEMBER_ME_ATTRIBUTE));
        long refreshMinutes = refreshMinutes(remember);

        // 계정당 세션 하나: 새 세션을 열면 다른 기기의 토큰은 다음 요청에서 거부된다
        String sessionId = loginSessionService.start(loginId, Duration.ofMinutes(refreshMinutes));

        // JWT 클레임에 권한을 포함 -> 인가 판정을 DB 조회 없이 토큰만으로 수행
        // typ 클레임으로 용도를 구분해 RefreshToken이 AccessToken으로 쓰이는 것을 막는다
        String accessToken = jwtUtil.generateToken(
                TokenClaims.access(member.getMemberId(), loginId, role, sessionId), ACCESS_TOKEN_MINUTES);
        String refreshToken = jwtUtil.generateToken(
                TokenClaims.refresh(member.getMemberId(), loginId, role, sessionId, remember), refreshMinutes);
        securityTokenService.saveRefreshToken(loginId, refreshToken, refreshMinutes);

        // 경로 "/"로 발급되던 이전 쿠키를 지우고 새 쿠키(/api/auth 한정)를 내려준다
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookieFactory.expireLegacy());
        response.addHeader(HttpHeaders.SET_COOKIE,
                refreshCookieFactory.issue(refreshToken, remember, refreshMinutes * 60));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("accessToken", accessToken);
        body.put("loginId", loginId);
        body.put("nickname", member != null ? member.displayName() : loginId);
        body.put("role", role);

        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().println(new Gson().toJson(body));
    }
}
