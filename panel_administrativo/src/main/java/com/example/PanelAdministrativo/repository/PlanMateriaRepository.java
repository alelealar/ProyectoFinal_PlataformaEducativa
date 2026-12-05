package com.example.PanelAdministrativo.repository;

import com.example.PanelAdministrativo.model.PlanMateria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PlanMateriaRepository extends JpaRepository<PlanMateria, Long> {

    List<PlanMateria> findByMateria_Id(Long materiaId);
}
