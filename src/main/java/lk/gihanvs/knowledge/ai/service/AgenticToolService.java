package lk.gihanvs.knowledge.ai.service;

import lk.gihanvs.knowledge.ai.entity.EmailOutbox;
import lk.gihanvs.knowledge.ai.entity.SupportTicket;
import lk.gihanvs.knowledge.ai.entity.ToolCallLog;
import lk.gihanvs.knowledge.ai.repository.EmailOutboxRepository;
import lk.gihanvs.knowledge.ai.repository.SupportTicketRepository;
import lk.gihanvs.knowledge.ai.repository.ToolCallLogRepository;
import lk.gihanvs.knowledge.ai.repository.VectorEmbeddingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Bounded Agentic Tool-Calling Registry implementing the three proposal-scoped actions:
 * 1. createTicket
 * 2. createSummaryEmail
 * 3. queryDatabaseStats
 */
@Service
@Transactional
public class AgenticToolService {

    private static final Logger log = LoggerFactory.getLogger(AgenticToolService.class);

    private final SupportTicketRepository ticketRepository;
    private final EmailOutboxRepository emailRepository;
    private final ToolCallLogRepository toolCallLogRepository;
    private final VectorEmbeddingRepository vectorEmbeddingRepository;

    public AgenticToolService(
            SupportTicketRepository ticketRepository,
            EmailOutboxRepository emailRepository,
            ToolCallLogRepository toolCallLogRepository,
            VectorEmbeddingRepository vectorEmbeddingRepository
    ) {
        this.ticketRepository = ticketRepository;
        this.emailRepository = emailRepository;
        this.toolCallLogRepository = toolCallLogRepository;
        this.vectorEmbeddingRepository = vectorEmbeddingRepository;
    }

    public Map<String, Object> createTicket(String title, String description, String priority) {
        SupportTicket ticket = ticketRepository.save(new SupportTicket(title, description, priority));
        String summary = String.format("Created Support Ticket #%s (Priority: %s, Status: %s)",
                ticket.getId().toString().substring(0, 8), ticket.getPriority(), ticket.getStatus());
        toolCallLogRepository.save(new ToolCallLog("createTicket",
                "title=" + title + ", priority=" + ticket.getPriority(), "SUCCESS", summary));
        log.info("Agentic tool executed: {}", summary);
        return Map.of(
                "toolName", "createTicket",
                "status", "SUCCESS",
                "ticketId", ticket.getId().toString(),
                "summary", summary
        );
    }

    public Map<String, Object> createSummaryEmail(String recipient, String subject, String body) {
        EmailOutbox email = emailRepository.save(new EmailOutbox(recipient, subject, body));
        String summary = String.format("Drafted & queued summary email to %s (Subject: '%s', ID: %s)",
                email.getRecipient(), email.getSubject(), email.getId().toString().substring(0, 8));
        toolCallLogRepository.save(new ToolCallLog("createSummaryEmail",
                "recipient=" + recipient + ", subject=" + subject, "SUCCESS", summary));
        log.info("Agentic tool executed: {}", summary);
        return Map.of(
                "toolName", "createSummaryEmail",
                "status", "SUCCESS",
                "emailId", email.getId().toString(),
                "summary", summary
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> queryDatabaseStats() {
        long indexedChunks = vectorEmbeddingRepository.count();
        long openTickets = ticketRepository.count();
        long sentEmails = emailRepository.count();
        String summary = String.format("System Stats — Indexed Vector Chunks: %d, Support Tickets: %d, Summary Emails: %d",
                indexedChunks, openTickets, sentEmails);
        toolCallLogRepository.save(new ToolCallLog("queryDatabaseStats", "scope=system_stats", "SUCCESS", summary));
        log.info("Agentic tool executed: {}", summary);
        return Map.of(
                "toolName", "queryDatabaseStats",
                "status", "SUCCESS",
                "indexedChunks", indexedChunks,
                "openTickets", openTickets,
                "sentEmails", sentEmails,
                "summary", summary
        );
    }

    @Transactional(readOnly = true)
    public List<ToolCallLog> getRecentToolCalls() {
        return toolCallLogRepository.findTop20ByOrderByCreatedAtDesc();
    }
}
