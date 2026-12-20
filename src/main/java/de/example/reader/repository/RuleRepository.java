package de.example.reader.repository;

import de.example.reader.domain.Rule;
import de.example.reader.domain.RuleScope;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RuleRepository extends JpaRepository<Rule, Long> {

    @Query("select r from Rule r order by r.position, r.id")
    List<Rule> findAllOrdered();

    @Query("select r from Rule r where r.enabled = true order by r.position, r.id")
    List<Rule> findEnabledOrdered();

    @Query("select coalesce(max(r.position), -1) from Rule r")
    int maxPosition();

    @Query("select r from Rule r where r.scopeType = :scope and r.scopeId = :scopeId order by r.position, r.id")
    List<Rule> findByScope(@Param("scope") RuleScope scope, @Param("scopeId") Long scopeId);

    /** Bedingungen und Aktionen löscht die Datenbank mit (on delete cascade). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Rule r where r.scopeType = :scope and r.scopeId = :scopeId")
    int deleteByScope(@Param("scope") RuleScope scope, @Param("scopeId") Long scopeId);
}
