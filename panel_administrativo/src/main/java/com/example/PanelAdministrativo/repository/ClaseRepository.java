package com.example.PanelAdministrativo.repository;

import com.example.PanelAdministrativo.model.Clase;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ClaseRepository extends JpaRepository<Clase, Long> {

    @Query("SELECT c FROM Clase c JOIN c.materia.planMaterias pm WHERE pm.planEstudio.carrera.nombre = :nombreCarrera")
    List<Clase> findByCarreraNombre(@Param("nombreCarrera") String nombreCarrera);

    List<Clase> findByPeriodoEscolar_Id(Long periodoEscolarId);

    boolean existsByClaveIgnoreCase(String clave);

    boolean existsByClaveIgnoreCaseAndIdNot(String clave, Long id);

    long countByMateria_Id(Long materiaId);

    long countByMaestro_Id(Long maestroId);

    long countByPeriodoEscolar_Id(Long periodoId);

    /**
     * Consulta una clase por su identificador adquiriendo un bloqueo pesimista de escritura
     * ({@code PESSIMISTIC_WRITE}) para serializar inscripciones concurrentes al último cupo disponible.
     *
     * @param id identificador único de la clase
     * @return clase encontrada con bloqueo exclusivo durante la transacción activa
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Clase c WHERE c.id = :id")
    Optional<Clase> findByIdWithLock(@Param("id") Long id);
}
