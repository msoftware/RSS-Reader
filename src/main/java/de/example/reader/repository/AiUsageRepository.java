package de.example.reader.repository;

import de.example.reader.domain.AiUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface AiUsageRepository extends JpaRepository<AiUsage, LocalDate> {

    @Modifying
    @Query("delete from AiUsage u where u.day < :before")
    int deleteOlderThan(@Param("before") LocalDate before);

    /** Zählt einen Aufruf, auch wenn mehrere Threads gleichzeitig zählen. */
    @Modifying
    @Query(value = """
            merge into ai_usage t
            using (values (cast(:day as date), :chat, :embedding, cast(:tokensIn as bigint), cast(:tokensOut as bigint)))
                as s(usage_day, chat_requests, embedding_requests, tokens_in, tokens_out)
            on t.usage_day = s.usage_day
            when matched then update set chat_requests = t.chat_requests + s.chat_requests,
                embedding_requests = t.embedding_requests + s.embedding_requests,
                tokens_in = t.tokens_in + s.tokens_in, tokens_out = t.tokens_out + s.tokens_out
            when not matched then insert (usage_day, chat_requests, embedding_requests, tokens_in, tokens_out)
                values (s.usage_day, s.chat_requests, s.embedding_requests, s.tokens_in, s.tokens_out)
            """, nativeQuery = true)
    void add(@Param("day") LocalDate day, @Param("chat") int chat, @Param("embedding") int embedding,
             @Param("tokensIn") long tokensIn, @Param("tokensOut") long tokensOut);
}
