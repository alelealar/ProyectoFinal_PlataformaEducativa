package com.example.PanelAdministrativo.repository;


import com.example.PanelAdministrativo.model.HorarioClase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HorarioClaseRepository extends JpaRepository<HorarioClase, Long> {

    List<HorarioClase> findByClase_PeriodoEscolar_Id(Long periodoEscolarId);

    void deleteByClase_Id(Long claseId);
}
