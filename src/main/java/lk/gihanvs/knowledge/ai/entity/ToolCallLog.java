package lk.gihanvs.knowledge.ai.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tool_calls")
public class ToolCallLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tool_name", nullable = false, length = 100)
    private String toolName;

    @Column(columnDefinition = "TEXT")
    private String arguments;

    @Column(name = "result_status", nullable = false, length = 40)
    private String resultStatus;

    @Column(name = "result_summary", columnDefinition = "TEXT")
    private String resultSummary;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ToolCallLog() {}

    public ToolCallLog(String toolName, String arguments, String resultStatus, String resultSummary) {
        this.toolName = toolName;
        this.arguments = arguments;
        this.resultStatus = resultStatus;
        this.resultSummary = resultSummary;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getToolName() { return toolName; }
    public String getArguments() { return arguments; }
    public String getResultStatus() { return resultStatus; }
    public String getResultSummary() { return resultSummary; }
    public Instant getCreatedAt() { return createdAt; }
}
