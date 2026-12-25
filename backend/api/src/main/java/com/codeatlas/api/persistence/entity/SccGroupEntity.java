package com.codeatlas.api.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "scc_groups")
public class SccGroupEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_id", nullable = false)
    private AnalysisEntity analysis;

    @Column(name = "scc_index", nullable = false)
    private int sccIndex;

    @Column(name = "is_cyclic", nullable = false)
    private boolean cyclic;

    @Column(name = "is_self_loop", nullable = false)
    private boolean selfLoop;

    @Column(name = "member_count", nullable = false)
    private int memberCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "representative_cycle", nullable = false, columnDefinition = "jsonb")
    private List<String> representativeCycle;

    protected SccGroupEntity() {
    }

    public SccGroupEntity(
            UUID id,
            AnalysisEntity analysis,
            int sccIndex,
            boolean cyclic,
            boolean selfLoop,
            int memberCount,
            List<String> representativeCycle
    ) {
        this.id = id;
        this.analysis = analysis;
        this.sccIndex = sccIndex;
        this.cyclic = cyclic;
        this.selfLoop = selfLoop;
        this.memberCount = memberCount;
        this.representativeCycle = representativeCycle == null ? List.of() : List.copyOf(representativeCycle);
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    public UUID getId() { return id; }
    public AnalysisEntity getAnalysis() { return analysis; }
    public int getSccIndex() { return sccIndex; }
    public boolean isCyclic() { return cyclic; }
    public boolean isSelfLoop() { return selfLoop; }
    public int getMemberCount() { return memberCount; }
    public List<String> getRepresentativeCycle() { return representativeCycle; }
}
