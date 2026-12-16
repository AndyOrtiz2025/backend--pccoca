package gt.pccoca.backend.procesos.repository;

import gt.pccoca.backend.procesos.entity.HistorialVaciado;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HistorialVaciadoRepository extends JpaRepository<HistorialVaciado, String> {
}
