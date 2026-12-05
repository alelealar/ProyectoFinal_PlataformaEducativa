package com.example.PanelAdministrativo.repository;

import com.example.PanelAdministrativo.model.PlanEstudio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PlanEstudioRepository extends JpaRepository<PlanEstudio, Long> {

    List<PlanEstudio> findByActivoTrueOrderByClaveAsc();
}
