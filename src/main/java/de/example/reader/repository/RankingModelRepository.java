package de.example.reader.repository;

import de.example.reader.domain.RankingModel;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RankingModelRepository extends JpaRepository<RankingModel, Integer> {
}
