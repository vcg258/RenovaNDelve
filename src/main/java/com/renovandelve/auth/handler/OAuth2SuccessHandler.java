package com.renovandelve.auth.handler;

import com.google.gson.Gson;
import com.renovandelve.auth.service.redis.LoginSessionService;
import com.renovandelve.auth.service.redis.SecurityTokenService;
import com.renovandelve.auth.util.JwtUtil;
import com.renovandelve.auth.util.RefreshCookieFactory;
import com.renovandelve.auth.util.TokenClaims;
import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.member.repository.MemberRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

@Slf4j
public class OAuth2SuccessHandler extends SimpleUrlAuthenticationSuccessHandler {
    private final JwtUtil jwtUtil;
    private final SecurityTokenService securityTokenService;
    private final RefreshCookieFactory refreshCookieFactory;
    private final MemberRepository memberRepository;
    private final LoginSessionService loginSessionService;

    public OAuth2SuccessHandler(JwtUtil jwtUtil, SecurityTokenService securityTokenService,
                                RefreshCookieFactory refreshCookieFactory, MemberRepository memberRepository,
                                LoginSessionService loginSessionService) {
        this.memberRepository = memberRepository;
        this.loginSessionService = loginSessionService;
        this.jwtUtil = jwtUtil;
        this.securityTokenService = securityTokenService;
        this.refreshCookieFactory = refreshCookieFactory;
    }

    /**
     * 구글 로그인 성공 시 토큰을 발급한다 (미완성 기능: 소셜 회원은 loginId가 없다).
     */
    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication) throws IOException, ServletException {
        OAuth2User oAuth2User = (OAuth2User) authentication.getPrincipal();
        String socialId = (String) oAuth2User.getAttribute("sub");
        // 경계: 소셜 ID로 회원을 한 번 찾아 PK를 토큰에 싣는다 (Oauth2UserService가 먼저 가입시킨다)
        MemberEntity member = memberRepository.findBySocialId(socialId)
                .orElseThrow(() -> new IllegalStateException("소셜 로그인은 통과했는데 회원이 없다."));

        // 계정당 세션 하나 (구글 로그인에는 로그인 상태 유지를 고르는 화면이 없어 유지하지 않는다)
        String sessionId = loginSessionService.start(socialId,
                Duration.ofMinutes(LoginSuccessHandler.REFRESH_TOKEN_MINUTES));

        // AccessToken 발급
        String accessToken = jwtUtil.generateToken(
                TokenClaims.access(member.getMemberId(), socialId, "USER", sessionId), LoginSuccessHandler.ACCESS_TOKEN_MINUTES);

        // RefreshToken 발급
        String refreshToken = jwtUtil.generateToken(
                TokenClaims.refresh(member.getMemberId(), socialId, "USER", sessionId, false),
                LoginSuccessHandler.REFRESH_TOKEN_MINUTES);

        // Redis 저장
        securityTokenService.saveRefreshToken(socialId, refreshToken, LoginSuccessHandler.REFRESH_TOKEN_MINUTES);

        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookieFactory.issueSession(refreshToken));

        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().println(new Gson().toJson(Map.of("accessToken", accessToken)));
    }
}
