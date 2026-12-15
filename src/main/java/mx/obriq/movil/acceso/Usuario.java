package mx.obriq.movil.acceso;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(schema = "acceso", name = "usuario")
public class Usuario {
    @Id
    private Long id;

    @Column(name = "nombre_usuario", nullable = false, columnDefinition = "text")
    private String nombreUsuario;

    @Column(nullable = false, columnDefinition = "text")
    private String estado;

    @Column(name = "contrasena_hash", columnDefinition = "text")
    private String contrasenaHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    protected Usuario() {
    }
}
