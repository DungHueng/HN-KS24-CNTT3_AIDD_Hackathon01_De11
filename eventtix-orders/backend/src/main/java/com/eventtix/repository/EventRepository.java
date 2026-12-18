package com.eventtix.repository;

import com.eventtix.model.Event;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {
  List<Event> findAllByOrderByIdAsc();
}
