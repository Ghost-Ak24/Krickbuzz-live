package in.krikbuzz.live.ai;

import java.util.Optional;

public interface AiGateway {
    enum Mode { MOCK, HYBRID, FULL_AI }
    enum Client { COMMENTARY, QA, MODERATION }
    Mode mode();
    Optional<String> request(Client client, String instructions, Object facts, boolean summary);
}
