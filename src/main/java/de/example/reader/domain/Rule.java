package de.example.reader.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.util.ArrayList;
import java.util.List;

/** Regel, die neue Artikel prüft und Aktionen auslöst (Abschnitt 10.2). */
@Entity
@Table(name = "rule")
public class Rule {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "rule_seq")
    @SequenceGenerator(name = "rule_seq", sequenceName = "rule_seq", allocationSize = 50)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope_type", nullable = false, length = 10)
    private RuleScope scopeType = RuleScope.ALL;

    @Column(name = "scope_id")
    private Long scopeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_mode", nullable = false, length = 5)
    private MatchMode matchMode = MatchMode.ALL;

    @Column(name = "stop_processing", nullable = false)
    private boolean stopProcessing;

    @OneToMany(mappedBy = "rule", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    @Fetch(FetchMode.SUBSELECT)
    private List<RuleCondition> conditions = new ArrayList<>();

    @OneToMany(mappedBy = "rule", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    @Fetch(FetchMode.SUBSELECT)
    private List<RuleAction> actions = new ArrayList<>();

    protected Rule() {
    }

    public Rule(String name) {
        this.name = name;
    }

    /** Ersetzt die Bedingungen; die Reihenfolge der Liste bestimmt die Position. */
    public void replaceConditions(List<RuleCondition> replacement) {
        conditions.clear();
        int position = 0;
        for (RuleCondition condition : replacement) {
            condition.attach(this, position++);
            conditions.add(condition);
        }
    }

    /** Ersetzt die Aktionen; die Reihenfolge der Liste bestimmt die Position. */
    public void replaceActions(List<RuleAction> replacement) {
        actions.clear();
        int position = 0;
        for (RuleAction action : replacement) {
            action.attach(this, position++);
            actions.add(action);
        }
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }

    public RuleScope getScopeType() {
        return scopeType;
    }

    public void setScopeType(RuleScope scopeType) {
        this.scopeType = scopeType;
    }

    public Long getScopeId() {
        return scopeId;
    }

    public void setScopeId(Long scopeId) {
        this.scopeId = scopeId;
    }

    public MatchMode getMatchMode() {
        return matchMode;
    }

    public void setMatchMode(MatchMode matchMode) {
        this.matchMode = matchMode;
    }

    public boolean isStopProcessing() {
        return stopProcessing;
    }

    public void setStopProcessing(boolean stopProcessing) {
        this.stopProcessing = stopProcessing;
    }

    public List<RuleCondition> getConditions() {
        return conditions;
    }

    public List<RuleAction> getActions() {
        return actions;
    }
}
