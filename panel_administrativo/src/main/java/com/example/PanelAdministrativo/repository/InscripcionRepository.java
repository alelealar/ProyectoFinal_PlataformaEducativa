package com.example.PanelAdministrativo.repository;

import com.example.PanelAdministrativo.model.EstadoInscripcion;
import com.example.PanelAdministrativo.model.Inscripcion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InscripcionRepository extends JpaRepository<Inscripcion, Long> {

    @Query("SELECT i FROM Inscripcion i WHERE i.alumno.id = :alumnoId " +
           "AND i.clase.periodoEscolar.id = :periodoId AND i.estado <> :estadoBaja")
    List<Inscripcion> findActivasDelPeriodo(@Param("alumnoId") Long alumnoId,
                                            @Param("periodoId") Long periodoId,
                                            @Param("estadoBaja") EstadoInscripcion estadoBaja);

    @Query("SELECT i FROM Inscripcion i WHERE i.alumno.id = :alumnoId " +
           "AND i.clase.periodoEscolar.activo = false AND i.estado <> :estadoBaja " +
           "ORDER BY i.clase.periodoEscolar.fechaInicio DESC")
    List<Inscripcion> findHistorialArchivado(@Param("alumnoId") Long alumnoId,
                                             @Param("estadoBaja") EstadoInscripcion estadoBaja);

    /**
     * Obtiene los identificadores únicos de las materias que el alumno ya aprobó.
     *
     * @param alumnoId identificador del alumno
     * @param estadoAprobada estado que representa aprobación ({@link EstadoInscripcion#APROBADA})
     * @return lista sin duplicados de IDs de materias aprobadas
     */
    @Query("SELECT DISTINCT m.id FROM Inscripcion i " +
           "JOIN i.clase c " +
           "JOIN c.materia m " +
           "WHERE i.alumno.id = :alumnoId AND i.estado = :estadoAprobada")
    List<Long> findMateriaIdsAprobadas(@Param("alumnoId") Long alumnoId,
                                       @Param("estadoAprobada") EstadoInscripcion estadoAprobada);

    /**
     * Obtiene las inscripciones activas (diferentes de {@link EstadoInscripcion#BAJA}) de una clase
     * usando bloqueo pesimista para leer siempre el conteo confirmado más reciente bajo concurrencia.
     *
     * @param claseId identificador de la clase
     * @param estadoBaja estado excluido ({@link EstadoInscripcion#BAJA})
     * @return lista de inscripciones activas confirmadas de la clase
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inscripcion i WHERE i.clase.id = :claseId AND i.estado <> :estadoBaja")
    List<Inscripcion> findActivasPorClaseWithLock(@Param("claseId") Long claseId,
                                                  @Param("estadoBaja") EstadoInscripcion estadoBaja);

    /**
     * Cuenta todas las inscripciones de una clase, incluidas las dadas de baja, porque todas
     * referencian la clase y bloquean su eliminación.
     *
     * @param claseId identificador de la clase
     * @return número de inscripciones registradas en la clase
     */
    long countByClase_Id(Long claseId);

    /**
     * Cuenta las inscripciones de un alumno, incluidas las dadas de baja, para bloquear su eliminación.
     */
    long countByAlumno_Id(Long alumnoId);
}
