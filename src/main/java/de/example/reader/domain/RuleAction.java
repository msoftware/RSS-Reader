package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

@Entity
@Table(name = "rule_action")
public class RuleAction {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "rule_action_seq")
    @SequenceGenerator(name = "rule_action_seq", sequenceName = "rule_action_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rule_id")
    private Rule rule;

    @Column(nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ActionType type;

    /** Ziel der Aktion {@link ActionType#SAVE}. */
    @Column(name = "save_folder_id")
    private Long saveFolderId;

    /** Priorität der Aktion {@link ActionType#NOTIFY} (1 bis 5), {@code null} = Standard-Priorität. */
    private Integer priority;

    protected RuleAction() {
    }

    public RuleAction(ActionType type, Long saveFolderId, Integer priority) {
        this.type = type;
        this.saveFolderId = saveFolderId;
        this.priority = priority;
    }

    void attach(Rule rule, int position) {
        this.rule = rule;
        this.position = position;
    }

    public Long getId() {
        return id;
    }

    public int getPosition() {
        return position;
    }

    public ActionType getType() {
        return type;
    }

    public Long getSaveFolderId() {
        return saveFolderId;
    }

    public Integer getPriority() {
        return priority;
    }
}
