package in.krikbuzz.live.prediction;

import in.krikbuzz.live.shared.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/{id}")
@Profile("!test")
class PredictionController {
    private final CurrentUser user;
    private final PredictionService predictions;

    PredictionController(CurrentUser user, PredictionService predictions) {
        this.user = user;
        this.predictions = predictions;
    }

    record Request(@Positive Long cycle, @Min(1) @Max(2) int innings, @Min(1) @Max(20) int over,
                   @NotNull @Pattern(regexp = "0-5|6-10|11[+]") String bucket) {}
    record Picks(List<PredictionService.Pick> picks) {}

    @PostMapping("/predictions")
    @ResponseStatus(HttpStatus.CREATED)
    PredictionService.Pick submit(@PathVariable String id, @Valid @RequestBody Request body) {
        return predictions.submit(id, user.require().id(), body);
    }

    @GetMapping("/predictions/me")
    Picks own(@PathVariable String id) {
        return new Picks(predictions.own(id, user.require().id()));
    }

    @GetMapping("/leaderboard")
    PredictionService.Board board(@PathVariable String id, @RequestParam(required = false) @Positive Long cycle) {
        return predictions.board(id, cycle);
    }
}
