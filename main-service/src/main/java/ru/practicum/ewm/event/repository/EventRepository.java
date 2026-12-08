package ru.practicum.ewm.event.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.ewm.event.model.Event;
import ru.practicum.ewm.event.model.EventState;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findByInitiatorId(Long userId, Pageable pageable);

    Optional<Event> findByIdAndInitiatorId(Long eventId, Long userId);

    @Query(value = "SELECT * FROM events", nativeQuery = true)
    List<Event> findEventsForAdmin(Pageable pageable);

    @Query(value = "SELECT * FROM events WHERE state = 'PUBLISHED'", nativeQuery = true)
    List<Event> findAllPublishedEvents(Pageable pageable);

    boolean existsByCategoryId(Long catId);

    @Query("SELECT e.state, COUNT(e) FROM Event e WHERE e.createdOn BETWEEN :start AND :end GROUP BY e.state")
    List<Object[]> countGroupByState(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT e.category.name, COUNT(e) FROM Event e WHERE e.createdOn BETWEEN :start AND :end"
            + " GROUP BY e.category.name ORDER BY COUNT(e) DESC")
    List<Object[]> countGroupByCategory(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT e.initiator.name, COUNT(e) FROM Event e WHERE e.createdOn BETWEEN :start AND :end"
            + " GROUP BY e.initiator.name ORDER BY COUNT(e) DESC")
    List<Object[]> countGroupByInitiator(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query(value = "SELECT CAST(created_on AS date) AS d, COUNT(*) FROM events"
            + " WHERE created_on BETWEEN :start AND :end GROUP BY d ORDER BY d", nativeQuery = true)
    List<Object[]> countPerDay(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    List<Event> findTop10ByStateOrderByConfirmedRequestsDesc(EventState state);
}