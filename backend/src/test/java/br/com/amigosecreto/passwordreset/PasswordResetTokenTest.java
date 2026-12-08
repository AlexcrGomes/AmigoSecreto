package br.com.amigosecreto.passwordreset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordResetTokenTest {

    @Test
    void generatesBase64UrlTokenOf32BytesWithoutPadding() {
        String token = PasswordResetToken.generate();

        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]{43}");
    }

    @Test
    void aThousandTokensAreAllDifferent() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            tokens.add(PasswordResetToken.generate());
        }

        assertThat(tokens).hasSize(1000);
    }

    @Test
    void hashIsLowercaseHexSha256WithSixtyFourCharacters() {
        // SHA-256("abc") — vetor de teste conhecido
        assertThat(PasswordResetToken.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void hashIsDeterministicAndDifferentFromTheToken() {
        String token = PasswordResetToken.generate();

        assertThat(PasswordResetToken.hash(token))
                .isEqualTo(PasswordResetToken.hash(token))
                .hasSize(64)
                .matches("[0-9a-f]{64}")
                .isNotEqualTo(token);
    }

    @Test
    void differentTokensHaveDifferentHashes() {
        assertThat(PasswordResetToken.hash(PasswordResetToken.generate()))
                .isNotEqualTo(PasswordResetToken.hash(PasswordResetToken.generate()));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void emptyOrNullTokenIsRefused(String token) {
        assertThatIllegalArgumentException().isThrownBy(() -> PasswordResetToken.hash(token));
    }
}
