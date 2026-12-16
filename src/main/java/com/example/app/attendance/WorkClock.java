package com.example.app.attendance;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

/** Server time for attendance, always Asia/Seoul. Tests swap the clock with {@link #setClock}. */
@Component
public class WorkClock {

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private Clock clock = Clock.system(ZONE);

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    /** For tests only; pass null to go back to the system clock. */
    public void setClock(Clock clock) {
        this.clock = clock == null ? Clock.system(ZONE) : clock;
    }
}
