package campus.melody.model;

import java.time.LocalDate;
import java.util.List;

public record CafeteriaWeek(
        LocalDate weekStart,
        LocalDate weekEnd,
        List<CafeteriaMenu> days) {}
