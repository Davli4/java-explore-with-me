package ru.practicum.ewm.request.repository;

import ru.practicum.ewm.request.model.Request;
import ru.practicum.ewm.request.model.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RequestRepository extends JpaRepository<Request, Long> {

    List<Request> findByRequesterId(Long userId);

    List<Request> findByEventId(Long eventId);

    Optional<Request> findByIdAndRequesterId(Long requestId, Long userId);

    int countByEventIdAndStatus(Long eventId, RequestStatus status);

    boolean existsByRequesterIdAndEventId(Long userId, Long eventId);

    @Query("SELECT r.status, COUNT(r) FROM Request r WHERE r.created BETWEEN :start AND :end GROUP BY r.status")
    List<Object[]> countGroupByStatus(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT r.requester.name, COUNT(r) FROM Request r WHERE r.created BETWEEN :start AND :end"
            + " GROUP BY r.requester.name ORDER BY COUNT(r) DESC")
    List<Object[]> countGroupByRequester(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query(value = "SELECT CAST(created AS date) AS d, COUNT(*) FROM requests"
            + " WHERE created BETWEEN :start AND :end GROUP BY d ORDER BY d", nativeQuery = true)
    List<Object[]> countPerDay(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}