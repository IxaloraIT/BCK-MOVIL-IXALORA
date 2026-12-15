package mx.obriq.movil.acceso;

import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UsuarioRepository extends Repository<Usuario, Long> {
    @Transactional(readOnly = true)
    @Query("""
            select usuario.id as usuarioId, usuario.contrasenaHash as contrasenaHash
            from Usuario usuario
            join usuario.empresa empresa
            where usuario.nombreUsuario = :nombreUsuario
                and usuario.estado = 'activo'
                and empresa.activa = true
                and usuario.contrasenaHash is not null
            """)
    Optional<CredencialLogin> buscarParaLogin(@Param("nombreUsuario") String nombreUsuario);

    interface CredencialLogin {
        Long getUsuarioId();

        String getContrasenaHash();
    }
}
