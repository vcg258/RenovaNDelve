package com.renovandelve.member.service.redis;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

/**
 * 이메일 인증 코드와 인증 확인증 (Redis TTL).
 *
 * - 코드는 6자리 숫자다. 메일로만 전달되고 서버에는 해시만 둔다. 주소마다 하나이고, 다시 받으면 이전 코드는 죽는다.
 * - 6자리라 대입으로 맞힐 수 있으므로, 한 코드에 틀릴 수 있는 횟수를 {@link #MAX_ATTEMPTS}로 묶는다. 다 틀리면 코드를 버린다.
 * - 코드가 맞으면 256비트 확인증을 내준다. 가입·이메일 변경 요청은 주소와 이 확인증을 함께 보내고,
 *   서버는 확인증이 그 주소의 것인지 본다. 키에는 주소 대신 해시를 쓴다 (Redis에 개인정보를 남기지 않는다).
 */
@Service
public class EmailVerificationStore {
    /** 코드 유효 시간 */
    public static final Duration CODE_TTL = Duration.ofMinutes(10);
    /** 확인증 유효 시간. 코드를 확인한 뒤 나머지 가입 항목을 채울 시간 */
    public static final Duration PROOF_TTL = Duration.ofMinutes(30);
    /** 코드 하나에 틀릴 수 있는 횟수 */
    public static final int MAX_ATTEMPTS = 5;

    private static final String CODE_PREFIX = "emailverify:code:";
    private static final String TRY_PREFIX = "emailverify:try:";
    private static final String PROOF_PREFIX = "emailverify:proof:";
    private static final int PROOF_BYTES = 32;
    private static final int MAX_PROOF_LENGTH = 128;

    private final RedisTemplate<String, String> redisTemplate;
    private final SecureRandom random = new SecureRandom();

    public EmailVerificationStore(@Qualifier("securityRedisTemplate") RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 새 코드를 만든다. 이 주소의 이전 코드와 틀린 횟수는 지워진다.
     *
     * @param address 정규화된 이메일 주소
     * @return 6자리 코드
     */
    public String issueCode(String address) {
        String code = "%06d".formatted(random.nextInt(1_000_000));
        String key = PasswordResetTokenStore.hashForKey(address);
        redisTemplate.opsForValue().set(CODE_PREFIX + key, PasswordResetTokenStore.hash(address + ":" + code), CODE_TTL);
        redisTemplate.delete(TRY_PREFIX + key);
        return code;
    }

    /**
     * 코드를 확인한다. 맞으면 코드를 지우고 확인증을 내준다. 틀리면 횟수를 세고, 한도에 이르면 코드를 버린다.
     *
     * @param address 정규화된 이메일 주소
     * @param code    입력한 코드
     * @return 확인증. 틀렸거나 만료됐거나 횟수를 넘겼으면 null
     */
    public String verify(String address, String code) {
        String key = PasswordResetTokenStore.hashForKey(address);
        String stored = redisTemplate.opsForValue().get(CODE_PREFIX + key);
        if (stored == null || code == null) return null;

        if (!stored.equals(PasswordResetTokenStore.hash(address + ":" + code.trim()))) {
            Long tries = redisTemplate.opsForValue().increment(TRY_PREFIX + key);
            if (tries != null && tries == 1) {
                redisTemplate.expire(TRY_PREFIX + key, CODE_TTL);
            }
            if (tries != null && tries >= MAX_ATTEMPTS) {
                redisTemplate.delete(CODE_PREFIX + key);
                redisTemplate.delete(TRY_PREFIX + key);
            }
            return null;
        }

        // 같은 코드로 동시에 두 번 확인해도 확인증은 하나만 나간다
        if (redisTemplate.opsForValue().getAndDelete(CODE_PREFIX + key) == null) return null;
        redisTemplate.delete(TRY_PREFIX + key);

        byte[] bytes = new byte[PROOF_BYTES];
        random.nextBytes(bytes);
        String proof = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redisTemplate.opsForValue().set(PROOF_PREFIX + PasswordResetTokenStore.hash(proof), address, PROOF_TTL);
        return proof;
    }

    /**
     * 확인증이 이 주소를 인증한 것인지 본다. 소비하지 않는다 (가입이 다른 이유로 실패하면 다시 쓸 수 있게).
     *
     * @param proof   확인증
     * @param address 정규화된 이메일 주소
     * @return 맞으면 true
     */
    public boolean matches(String proof, String address) {
        if (proof == null || proof.isBlank() || proof.length() > MAX_PROOF_LENGTH || address == null) return false;
        return address.equals(redisTemplate.opsForValue().get(PROOF_PREFIX + PasswordResetTokenStore.hash(proof)));
    }

    /**
     * 확인증을 지운다. 가입·변경이 끝난 뒤 부른다.
     *
     * @param proof 확인증
     */
    public void discard(String proof) {
        if (proof == null || proof.isBlank() || proof.length() > MAX_PROOF_LENGTH) return;
        redisTemplate.delete(PROOF_PREFIX + PasswordResetTokenStore.hash(proof));
    }
}
