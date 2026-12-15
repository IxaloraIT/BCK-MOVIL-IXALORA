package mx.obriq.movil.acceso;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration(proxyBeanMethods = false)
class JwtConfig {
    static final String AUDIENCIA = "bck-obriq-mov";

    @Bean
    KeyPair clavesJwt(@Value("${obriq.movil.jwt.clave-privada}") Resource recurso)
            throws IOException, GeneralSecurityException {
        RSAPrivateKey privada;
        try (var entrada = recurso.getInputStream()) {
            privada = RsaKeyConverters.pkcs8().convert(entrada);
        }
        if (!(privada instanceof RSAPrivateCrtKey rsa) || rsa.getModulus().bitLength() < 2048) {
            throw new IllegalArgumentException("La clave JWT debe ser RSA PKCS#8 de al menos 2048 bits.");
        }
        var especificacion = new RSAPublicKeySpec(rsa.getModulus(), rsa.getPublicExponent());
        var publica = KeyFactory.getInstance("RSA").generatePublic(especificacion);
        return new KeyPair(publica, privada);
    }

    @Bean
    JwtEncoder jwtEncoder(KeyPair clavesJwt) {
        return NimbusJwtEncoder.withKeyPair((RSAPublicKey) clavesJwt.getPublic(), (RSAPrivateKey) clavesJwt.getPrivate())
                .algorithm(SignatureAlgorithm.RS256)
                .build();
    }

    @Bean
    JwtDecoder jwtDecoder(KeyPair clavesJwt, Clock reloj, @Value("${obriq.movil.jwt.emisor}") String emisor) {
        var decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) clavesJwt.getPublic())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        var expiracion = new JwtClaimValidator<Instant>(JwtClaimNames.EXP,
                exp -> exp != null && exp.isAfter(reloj.instant()));
        var inicio = new JwtClaimValidator<Instant>(JwtClaimNames.NBF,
                nbf -> nbf != null && !nbf.isAfter(reloj.instant()));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                expiracion, inicio, new JwtIssuerValidator(emisor), new JwtAudienceValidator(AUDIENCIA),
                new JwtClaimValidator<>(JwtClaimNames.SUB, Objects::nonNull)));
        return decoder;
    }
}
