package com.example.PanelAdministrativo.repository;

import com.example.PanelAdministrativo.model.Pago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PagoRepository extends JpaRepository<Pago, Long> {

    long countByPeriodoEscolar_Id(Long periodoId);

    //Consultar pagos por alumno
    java.util.List<Pago> findByAlumno_Id(Long alumnoId);

    //Consultar pagos por periodo escolar
    java.util.List<Pago> findByPeriodoEscolar_Id(Long periodoId);
    
}
