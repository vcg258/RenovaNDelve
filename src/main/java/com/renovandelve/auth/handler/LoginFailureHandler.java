package com.renovandelve.auth.handler;

import com.google.gson.Gson;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import java.io.IOException;
import java.util.Map;

/**
 * 로그인 실패 응답.
 * 계정 존재 여부가 드러나지 않도록 메시지를 통일하되, 정지 계정과 시도 제한은 명확히 안내한다.
 */
@Slf4j
@RequiredArgsConstructor
public class LoginFailureHandler implements AuthenticationFailureHandler {
    private final LoginAttemptService loginAttemptService;

    /**
     * 로그인 실패 응답을 만든다. 정지 계정, 잠김, 일반 실패(남은 횟수 안내)를 구분해 401로 알린다.
     */
    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        // 형식이 잘못된 요청(본문이 JSON이 아님, 아이디·비밀번호 없음, GET)은 인증 실패가 아니다.
        // 실패 횟수를 세지 않고 400으로 응답한다
        // (InternalAuthenticationServiceException은 회원 조회 중 내부 오류라 여기서 제외한다)
        if (exception instanceof AuthenticationServiceException
                && !(exception instanceof InternalAuthenticationServiceException)) {
            log.info("로그인 요청 형식 오류: {}", exception.getMessage());
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "로그인 요청 형식이 올바르지 않습니다.");
            return;
        }

        String loginId = (String) request.getAttribute("loginId");
        String attemptKey = (String) request.getAttribute(LoginAttemptService.ATTEMPT_KEY_ATTRIBUTE);
        String message;

        if (exception instanceof DisabledException) {
            message = "이용이 제한된 계정입니다. 운영자에게 문의해주세요.";
        } else if (loginAttemptService.isBlocked(attemptKey)) {
            message = "로그인 시도 횟수를 초과했습니다. %d분 후 다시 시도해주세요.".formatted(loginAttemptService.blockMinutes(attemptKey));
        } else {
            loginAttemptService.loginFailed(attemptKey);
            if (loginAttemptService.isBlocked(attemptKey)) {
                message = "로그인 시도 횟수를 초과했습니다. %d분 후 다시 시도해주세요.".formatted(loginAttemptService.blockMinutes(attemptKey));
            } else {
                message = "아이디 또는 비밀번호가 올바르지 않습니다. (남은 시도 %d회)"
                        .formatted(loginAttemptService.remainingAttempts(attemptKey));
            }
        }

        log.info("로그인 실패 loginId={} 원인={}", loginId, exception.getClass().getSimpleName());

        writeError(response, HttpServletResponse.SC_UNAUTHORIZED, message);
    }

    /** {"error": 문구} 형식으로 응답한다 */
    private void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().println(new Gson().toJson(Map.of("error", message)));
    }
}
