package mx.obriq.movil.acceso;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(schema = "catalogos", name = "empresa")
public class Empresa {
    @Id
    private Long id;

    @Column(nullable = false)
    private boolean activa;

    protected Empresa() {
    }
}
