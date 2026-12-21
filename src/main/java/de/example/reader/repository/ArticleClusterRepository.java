package de.example.reader.repository;

import de.example.reader.domain.ArticleCluster;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ArticleClusterRepository extends JpaRepository<ArticleCluster, Long> {

    @Query("""
            select new de.example.reader.repository.ClusterMember(a.id, a.clusterId, f.id,
                coalesce(f.customTitle, f.title, a.feedTitleSnapshot, f.feedUrl), a.title, a.link, a.read, a.publishedAt)
            from Article a left join a.feed f where a.clusterId in :clusterIds
            order by a.publishedAt, a.id
            """)
    List<ClusterMember> findMembers(@Param("clusterIds") Collection<Long> clusterIds);

    @Query("select a.id, a.clusterId from Article a where a.id in :ids and a.clusterId is not null")
    List<Object[]> findClusterIds(@Param("ids") Collection<Long> ids);
}
