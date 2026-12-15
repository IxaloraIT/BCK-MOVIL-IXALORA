package mx.obriq.movil.acceso;

import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
class AutenticacionService {
    private static final Duration VIGENCIA = Duration.ofHours(24);

    private final UsuarioRepository usuarios;
    private final PasswordEncoder contrasenas;
    private final JwtEncoder tokens;
    private final Clock reloj;
    private final String emisor;
    private final String hashDeRespaldo;

    AutenticacionService(UsuarioRepository usuarios, PasswordEncoder contrasenas, JwtEncoder tokens,
            Clock reloj, @Value("${obriq.movil.jwt.emisor}") String emisor) {
        this.usuarios = usuarios;
        this.contrasenas = contrasenas;
        this.tokens = tokens;
        this.reloj = reloj;
        this.emisor = emisor;
        // Mantiene el costo de Argon2 cuando el nombre de usuario no es elegible.
        this.hashDeRespaldo = contrasenas.encode(UUID.randomUUID().toString());
    }

    Optional<Jwt> autenticar(String usuario, String contrasena) {
        var cuenta = usuarios.buscarParaLogin(usuario);
        var hash = cuenta.map(UsuarioRepository.CredencialLogin::getContrasenaHash).orElse(hashDeRespaldo);
        if (!coincide(contrasena, hash)) {
            return Optional.empty();
        }
        return cuenta.map(credencial -> emitir(credencial.getUsuarioId()));
    }

    private boolean coincide(String contrasena, String hash) {
        try {
            return contrasenas.matches(contrasena, hash);
        } catch (IllegalArgumentException hashIncompatible) {
            contrasenas.matches(contrasena, hashDeRespaldo);
            return false;
        }
    }

    private Jwt emitir(long usuarioId) {
        var ahora = reloj.instant().truncatedTo(ChronoUnit.SECONDS);
        var claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .audience(List.of(JwtConfig.AUDIENCIA))
                .subject(Long.toString(usuarioId))
                .issuedAt(ahora)
                .notBefore(ahora)
                .expiresAt(ahora.plus(VIGENCIA))
                .id(UUID.randomUUID().toString())
                .claim("amr", List.of("pwd"))
                .build();
        return tokens.encode(JwtEncoderParameters.from(claims));
    }
}
