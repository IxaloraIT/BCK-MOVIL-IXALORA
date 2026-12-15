package mx.obriq.movil.acceso;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

@RestController
class LoginController {
    static final String RUTA = "/api/movil/login";

    private final AutenticacionService autenticacion;

    LoginController(AutenticacionService autenticacion) {
        this.autenticacion = autenticacion;
    }

    @PostMapping(path = RUTA, consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> login(@Valid @RequestBody LoginRequest solicitud) {
        var resultado = autenticacion.autenticar(solicitud.usuario(), solicitud.contrasena());
        if (resultado.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).cacheControl(CacheControl.noStore())
                    .body(new ErrorLogin("CREDENCIALES_INVALIDAS"));
        }
        var token = resultado.get();
        long vigencia = Duration.between(token.getIssuedAt(), token.getExpiresAt()).toSeconds();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new LoginResponse(token.getTokenValue(), "Bearer", vigencia));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ErrorLogin> solicitudInvalida() {
        return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
                .body(new ErrorLogin("SOLICITUD_INVALIDA"));
    }

    record LoginRequest(
            @JsonDeserialize(using = TextoJsonDeserializer.class) @NotBlank @Size(max = 254) String usuario,
            @JsonDeserialize(using = TextoJsonDeserializer.class) @NotBlank @Size(max = 1024) String contrasena) {
        @Override
        public String toString() {
            return "LoginRequest[credenciales omitidas]";
        }
    }

    record LoginResponse(String accessToken, String tokenType, long expiresIn) {
        @Override
        public String toString() {
            return "LoginResponse[token omitido]";
        }
    }

    record ErrorLogin(String codigo) {
    }

    static final class TextoJsonDeserializer extends ValueDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                return parser.getString();
            }
            return context.reportInputMismatch(this, "El campo debe ser una cadena JSON.");
        }
    }
}
