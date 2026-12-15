package mx.obriq.movil.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(LoginController.class)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({SecurityConfig.class, JwtConfig.class, AutenticacionService.class})
class LoginControllerTest {
    private static final String EMISOR = "https://movil.obriq.example";
    private static final Instant AHORA = Instant.parse("2026-11-27T14:00:00Z");
    private static final Duration VIGENCIA = Duration.ofHours(24);
    private static final String SOLICITUD = """
            {"usuario":"supervisor.prueba","contrasena":"password-pruebas"}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private PasswordEncoder contrasenas;

    @Autowired
    private JwtEncoder firmador;

    @Autowired
    private JwtDecoder verificador;

    @MockitoBean
    private UsuarioRepository usuarios;

    @MockitoBean
    private Clock reloj;

    @DynamicPropertySource
    static void configurarJwt(DynamicPropertyRegistry propiedades) throws GeneralSecurityException, IOException {
        var generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        var material = generador.generateKeyPair().getPrivate().getEncoded();
        var archivo = Files.createTempFile("obriq-mov-prueba-", ".pem");
        archivo.toFile().deleteOnExit();
        Files.writeString(archivo, """
                -----BEGIN PRIVATE KEY-----
                %s
                -----END PRIVATE KEY-----
                """.formatted(Base64.getMimeEncoder().encodeToString(material)));
        propiedades.add("obriq.movil.jwt.clave-privada", () -> archivo.toUri().toString());
        propiedades.add("obriq.movil.jwt.emisor", () -> EMISOR);
    }

    @BeforeEach
    void fijarReloj() {
        when(reloj.instant()).thenReturn(AHORA);
    }

    @Test
    void devuelveJwtFirmadoCon24HorasDeVigenciaSinCrearSesion() throws Exception {
        registrarCredencial(contrasenas.encode("password-pruebas"));

        var respuesta = mvc.perform(post(LoginController.RUTA)
                        .contentType(MediaType.APPLICATION_JSON).content(SOLICITUD))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(86400))
                .andReturn();

        String firmado = JsonPath.read(respuesta.getResponse().getContentAsString(), "$.accessToken");
        var jwt = verificador.decode(firmado);
        assertThat(jwt.getHeaders()).containsEntry("alg", "RS256");
        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(EMISOR);
        assertThat(jwt.getAudience()).containsExactly(JwtConfig.AUDIENCIA);
        assertThat(jwt.getClaimAsStringList("amr")).containsExactly("pwd");
        assertThat(jwt.getIssuedAt()).isEqualTo(AHORA);
        assertThat(jwt.getNotBefore()).isEqualTo(AHORA);
        assertThat(jwt.getExpiresAt()).isEqualTo(AHORA.plus(VIGENCIA));
        assertThat(respuesta.getRequest().getSession(false)).isNull();

        when(reloj.instant()).thenReturn(AHORA.plus(VIGENCIA));
        assertThatThrownBy(() -> verificador.decode(firmado)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rechazaJwtFirmadoParaOtraAudiencia() {
        var claims = JwtClaimsSet.builder().subject("42").issuer(EMISOR)
                .audience(List.of("otro-servicio")).issuedAt(AHORA)
                .notBefore(AHORA).expiresAt(AHORA.plus(VIGENCIA)).build();
        String firmado = firmador.encode(JwtEncoderParameters.from(claims)).getTokenValue();

        assertThatThrownBy(() -> verificador.decode(firmado)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rechazaContrasenaIncorrecta() throws Exception {
        registrarCredencial(contrasenas.encode("otra-contrasena"));
        esperarCredencialesInvalidas();
    }

    @Test
    void rechazaUsuarioSinCredencialElegible() throws Exception {
        when(usuarios.buscarParaLogin("supervisor.prueba")).thenReturn(Optional.empty());
        esperarCredencialesInvalidas();
    }

    @Test
    void rechazaHashIncompatible() throws Exception {
        registrarCredencial("{desconocido}hash");
        esperarCredencialesInvalidas();
    }

    @Test
    void rechazaSolicitudIncompleta() throws Exception {
        mvc.perform(post(LoginController.RUTA).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usuario":"supervisor.prueba"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
        verifyNoInteractions(usuarios);
    }

    @Test
    void rechazaContrasenaNumericaSinConvertirla() throws Exception {
        mvc.perform(post(LoginController.RUTA).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usuario":"supervisor.prueba","contrasena":1234}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
        verifyNoInteractions(usuarios);
    }

    private void registrarCredencial(String hash) {
        var cuenta = mock(UsuarioRepository.CredencialLogin.class);
        when(cuenta.getUsuarioId()).thenReturn(42L);
        when(cuenta.getContrasenaHash()).thenReturn(hash);
        when(usuarios.buscarParaLogin("supervisor.prueba")).thenReturn(Optional.of(cuenta));
    }

    private void esperarCredencialesInvalidas() throws Exception {
        mvc.perform(post(LoginController.RUTA).contentType(MediaType.APPLICATION_JSON).content(SOLICITUD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }
}
