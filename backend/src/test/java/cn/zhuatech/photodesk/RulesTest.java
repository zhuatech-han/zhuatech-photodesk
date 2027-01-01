package cn.zhuatech.photodesk;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RulesTest {
  @Test
  void money() {
    assertEquals(1234, Rules.money("12.34"));
    assertThrows(Problem.class, () -> Rules.money("12.333"));
  }

  @Test
  void edges() {
    assertFalse(Book.overlaps("08:00", "09:00", "09:00", "10:00"));
    assertTrue(Book.overlaps("08:00", "09:01", "09:00", "10:00"));
  }

  @Test
  void clock() {
    assertThrows(Problem.class, () -> Book.clock(Map.of("x", "24:00"), "x"));
    assertEquals("11:30", Book.plus("10:00", 90));
  }

  @Test
  void refund() {
    assertEquals(851, Book.back(1064, 80, 0));
    assertEquals(500, Book.back(1064, 80, 500));
    assertEquals(1064, Book.back(1064, 80, 1500));
  }

  @Test
  void weekdays() {
    assertThrows(Problem.class, () -> Book.days(Map.of("weekdays", "08")));
  }

  @Test
  void invalid() {
    assertThrows(Problem.class, () -> Book.date("2026-02-29"));
    assertThrows(Problem.class, () -> Rules.check(-1, "余额"));
  }

  @Test
  void password() {
    assertThrows(Problem.class, () -> Rules.password("短"));
    assertThrows(Problem.class, () -> Rules.password("中".repeat(25)));
  }

  @Test
  void role() {
    assertThrows(Problem.class, () -> new User(1, "visit", "访客", "customer", 1).require(false));
  }

  @Test
  void capacity() {
    var busy =
        java.util.List.<Map<String, Object>>of(
            Map.of("worker", 1, "project", 2, "zoneid", 3, "opening", "10:00", "closing", "11:00"));
    assertEquals(0, Book.room(busy, 1, 5, 3, "10:00", "11:00", 5, 3));
    assertEquals(0, Book.room(busy, 1, 2, 4, "10:00", "11:00", 5, 3));
    assertEquals(2, Book.room(busy, 1, 2, 3, "10:00", "11:00", 5, 3));
    assertEquals(0, Book.room(busy, 1, 2, 3, "11:00", "12:00", 1, 3));
  }

  @Test
  void images() {
    assertThrows(Problem.class, () -> Book.jpeg("cGhvdG8="));
  }
}
