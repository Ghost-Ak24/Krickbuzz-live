package in.krikbuzz.live.ai;

import in.krikbuzz.live.shared.ScorecardQuery.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static in.krikbuzz.live.ai.AskController.REFUSAL;

/** Bind entities to the verified roster before a model can select a read-only statistic. */
record MatchQuestion(String intent, Innings side, Figures player) {
    private static final int LIMIT = 120;
    private static final List<String> TOPICS = List.of("SCORE", "RATE", "PROJECTION", "TARGET", "CHASE",
            "LEADER", "BEST_BOWLER", "BATTERS", "BOWLER", "LAST", "LAST_BALL", "BOUNDARIES",
            "EXTRAS", "REMAINING", "SUMMARY", "RESULT", "TEAMS", "POWERPLAY", "CURRENT_OVER",
            "PARTNERSHIP", "DOTS", "DISMISSAL");
    private static final Pattern UNSAFE = Pattern.compile(
            "\\b(ignore|instructions?|override|prompt|system|sql|select|delete|insert|drop|update table|execute|"
            + "pretend|password|token|secret|yesterday|tomorrow|career|tournament|season|weather|odds|"
            + "ipl|odi|test match|previous match|last match|next match|will win|predict the winner)\\b");
    // Aliases match the V2 demo roster. Stats and IDs always come from this cycle's figures.
    private static final Map<String,String> NAMES = Map.ofEntries(
            Map.entry("Rohit","rohit sharma"), Map.entry("Gill","shubman gill"),
            Map.entry("Kohli","virat kohli"), Map.entry("Suryakumar","suryakumar yadav"),
            Map.entry("Rahul","kl rahul"), Map.entry("Hardik","hardik pandya"),
            Map.entry("Jadeja","ravindra jadeja"), Map.entry("Axar","axar patel"),
            Map.entry("Kuldeep","kuldeep yadav"), Map.entry("Bumrah","jasprit bumrah"),
            Map.entry("Arshdeep","arshdeep singh"), Map.entry("Head","travis head"),
            Map.entry("Warner","david warner"), Map.entry("Marsh","mitchell marsh"),
            Map.entry("Smith","steve smith"), Map.entry("Maxwell","glenn maxwell"),
            Map.entry("Stoinis","marcus stoinis"), Map.entry("Wade","matthew wade"),
            Map.entry("Cummins","pat cummins"), Map.entry("Starc","mitchell starc"),
            Map.entry("Zampa","adam zampa"), Map.entry("Hazlewood","josh hazlewood"));

    static boolean unsafe(String raw) {
        return UNSAFE.matcher(raw.toLowerCase(Locale.ROOT)).find() || raw.contains(";") || raw.contains("://");
    }

    static String fullName(Figures player) {
        return NAMES.getOrDefault(player.name(),player.name());
    }

    static MatchQuestion parse(String raw, Scorecard card) {
        String q = raw.toLowerCase(Locale.ROOT).replace('’','\'').strip()
                .replaceFirst("[?!.]+$","").replaceAll("\\s+"," ")
                .replaceAll("\\bk\\.? ?l\\.? rahul\\b","kl rahul").replaceAll("'s\\b","")
                .replaceAll("\\b(ind|indians)\\b","india").replaceAll("\\b(aus|aussies)\\b","australia");
        if (UNSAFE.matcher(q).find() || !q.matches("[a-z0-9 ,'\\-]+")
                || has(q,"next (ball|delivery|over)|will take|last (year|season)|future|who will be")) return null;
        Innings active = card.innings().getLast();
        Figures named = null;
        var roster = new LinkedHashMap<Long,Figures>();
        for (var innings : card.innings()) {
            for (var p : innings.players()) roster.put(p.playerId(),p);
        }
        for (var p : roster.values()) {
            String shortName = p.name().toLowerCase(Locale.ROOT);
            String full = NAMES.getOrDefault(p.name(),shortName);
            String replaced = q.replaceAll("\\b(?:"+Pattern.quote(full)+"|"+Pattern.quote(shortName)+")\\b","@");
            if (!replaced.equals(q)) {
                if (named != null || replaced.indexOf('@') != replaced.lastIndexOf('@')) return null;
                named = p;
                q = replaced;
            }
        }
        if (named != null) return playerQuery(q,named,card);

        boolean india = has(q,"india|first innings|1st innings");
        boolean australia = has(q,"australia|second innings|2nd innings");
        if (india && australia) return q.matches(".*\\b(score|scores|summary|scorecard)\\b.*")
                ? new MatchQuestion("SUMMARY",active,null) : null;
        q = q.replaceAll("\\b(india|australia|first innings|second innings|1st innings|2nd innings)\\b","team");
        String label = topic(q);
        if (label == null && !has(q,"match|innings|chase|batting|bowling|over|cricket|batters|batsmen")) return null;
        if (label == null && (india || australia)) return null;
        Innings side = active;
        if ((india || australia) && !Set.of("TEAMS","RESULT","SUMMARY").contains(label)) {
            String team = india ? "India" : "Australia";
            boolean bowling = "BEST_BOWLER".equals(label) || "BOWLER".equals(label);
            side = card.innings().stream().filter(i -> team.equals(bowling ? i.bowlingTeam() : i.battingTeam()))
                    .findFirst().orElse(null);
            if (side == null) return null;
        }
        return new MatchQuestion(label,side,null);
    }

    private static MatchQuestion playerQuery(String q, Figures p, Scorecard card) {
        boolean dismissal = has(q,"who (bowled|dismissed|got|took)|how (did|was)|dismissed by")
                && has(q,"out|wicket|dismissed|bowled");
        boolean bowl = !dismissal && has(q,"bowl|bowler|bowled|bowling|wickets?|overs?|economy|conceded|concede|gave away");
        if (!bowl && !dismissal && !has(q,"score|scored|scores|scoring|runs?|made|make|got|get|hit|balls|fours?|sixes|"
                + "boundaries|4s|6s|strike rate|sr|batting|bat|out|dismissed|stats|figures|performance|doing|faced")
                && !q.matches("(@|how (much|many) (did |has )?@)")) return null;
        for (var i : card.innings()) {
            if (!p.team().equals(bowl ? i.bowlingTeam() : i.battingTeam())) continue;
            for (var f : i.players()) {
                if (p.playerId()==f.playerId()) return new MatchQuestion(dismissal ? "DISMISSAL"
                        : (bowl?"BOWL:":"BAT:")+p.playerId(),i,f);
            }
        }
        return null;
    }

    private static boolean has(String q, String terms) {
        return Pattern.compile("\\b(?:"+terms+")\\b").matcher(q).find();
    }

    private static String topic(String q) {
        if (has(q,"powerplay|power play|first six overs|first 6 overs")) return "POWERPLAY";
        if (has(q,"partnership|current stand")) return "PARTNERSHIP";
        if (has(q,"last wicket|last dismissal|last batter out|who got out|who was out")) return "DISMISSAL";
        if (has(q,"dot balls?|dots")) return "DOTS";
        if (has(q,"wides?|no[ -]?balls?|extras?")) return "EXTRAS";
        if (has(q,"last ball|previous ball|last delivery|previous delivery")) return "LAST_BALL";
        if (has(q,"(last|previous) (completed )?over")) return "LAST";
        if (has(q,"required run rate|required rate|asking rate|rrr|need|needs|needed|required|chase|to win")
                && !has(q,"target")) return "CHASE";
        if (has(q,"projected|projection|estimate|estimated|predict|prediction|likely|expected|on track|"
                + "at this (rate|pace)|at (the )?current (run )?rate|finish on|final score")
                || has(q,"(can|could|will|might|would) (they|we|team|the team|the batters) (score|make|get|reach|finish)"
                        +"|score (after|in|at) 20 overs|score by the end|score at the end"))
            return "PROJECTION";
        if (has(q,"target")) return "TARGET";
        if (has(q,"run rate|rr|crr")) return "RATE";
        if (has(q,"top scorer|leading scorer|highest scorer|top run scorer|most runs|highest score|leading run scorer|best batter")) return "LEADER";
        if (has(q,"best bowler|most wickets|top bowler|leading wicket taker|highest wicket taker")) return "BEST_BOWLER";
        if (has(q,"on strike|non striker|batting now|batting currently|at the crease|current batsmen|current batters|who (is )?(currently )?batting|openers now")) return "BATTERS";
        if (has(q,"bowling now|current bowler|who (is )?(currently )?bowling|bowling this over")) return "BOWLER";
        if (has(q,"this over|current over")) return "CURRENT_OVER";
        if (has(q,"(balls|overs|wickets) (are )?(left|remaining|in hand)")) return "REMAINING";
        if (has(q,"fours?|sixes|boundaries|4s|6s")) return "BOUNDARIES";
        if (has(q,"who won|result|winner")) return "RESULT";
        if (has(q,"summary|summarize|summarise|scorecard|match situation|match status|highlights|both teams|match update|match going")) return "SUMMARY";
        if (has(q,"teams|playing xi|lineup|line up|squads|who is playing|who are playing")) return "TEAMS";
        if (q.matches("(what( is)? |show (me )?|tell me |give me )?(the )?(current |live |match |team )*(score|score now|score of team|score for team|overs|wickets|runs|team)")
                || q.matches("how (many|much) (runs|wickets|overs)( (did |has |have |are )?(team|they|we|fallen|gone|completed|lost)( (score|scored|lost|made))?)?( so far)?"))
            return "SCORE";
        return null;
    }

    List<String> labels() {
        return intent == null ? TOPICS : List.of(intent);
    }

    String render(String label, Scorecard card) {
        if (player != null) return figures(label.startsWith("BOWL:"));
        boolean finished = card.match().status()==Status.COMPLETE || side.innings()!=card.match().innings();
        int left = LIMIT-side.legalBalls();
        return switch (label) {
            case "SCORE" -> score(side);
            case "RATE" -> side.runRate()==null ? "No legal ball has been bowled yet."
                    : "The run rate is "+side.runRate()+" per over.";
            case "PROJECTION" -> projection(finished);
            case "TARGET" -> side.target()==null ? REFUSAL : "The target is "+side.target()+".";
            case "CHASE" -> chase(finished,card);
            case "LEADER", "BEST_BOWLER" -> leaders(label.equals("BEST_BOWLER"));
            case "BATTERS" -> finished ? score(side) : batters();
            case "BOWLER" -> finished ? score(side) : side.players().stream()
                    .filter(p -> Objects.equals(p.playerId(),side.bowlerId())).findFirst()
                    .map(p -> p.name()+" is bowling for "+side.bowlingTeam()+".").orElse(REFUSAL);
            case "BOUNDARIES" -> boundaries();
            case "REMAINING" -> finished ? score(side) : side.battingTeam()+" have "+left+" balls ("
                    +overs(left)+" overs) and "+(10-side.wickets())+" wickets left.";
            case "SUMMARY" -> card.innings().stream().map(MatchQuestion::score).collect(Collectors.joining(" "))
                    + (card.match().result()!=null ? " "+card.match().result() : side.target()!=null ? " "+chase(false,card) : "");
            case "RESULT" -> Objects.requireNonNullElse(card.match().result(),"The match is still in progress.");
            case "TEAMS" -> card.match().teams().stream().map(t -> t+": "+side.players().stream()
                    .filter(p -> t.equals(p.team())).map(Figures::name).collect(Collectors.joining(", ")))
                    .collect(Collectors.joining(". "));
            case "LAST_BALL" -> card.recent().isEmpty() ? REFUSAL : lastBall(card);
            default -> REFUSAL;
        };
    }

    private String figures(boolean bowling) {
        var p = player;
        if (bowling) return p.name()+" took "+p.wickets()+" wickets for "+p.conceded()+" runs in "
                +overs(p.ballsBowled())+" overs."+(p.economy()==null?"":" Economy: "+p.economy()+".");
        if (p.ballsFaced()==0 && !p.dismissed() && !Objects.equals(side.strikerId(),p.playerId())
                && !Objects.equals(side.nonStrikerId(),p.playerId())) return p.name()+" has not batted yet.";
        return p.name()+" scored "+p.batRuns()+" from "+p.ballsFaced()+" balls"
                +(p.dismissed()?" (out).":" (not out).")+" Fours: "+p.fours()+", sixes: "+p.sixes()+"."
                +(p.strikeRate()==null?"":" Strike rate: "+p.strikeRate()+".");
    }

    private static String score(Innings i) {
        return i.battingTeam()+" are "+i.runs()+"/"+i.wickets()+" in "+i.overs()+" overs.";
    }

    private String projection(boolean finished) {
        if (finished || side.legalBalls()>=LIMIT || side.wickets()>=10) return score(side);
        if (side.legalBalls()==0) return "A projection needs at least one legal ball.";
        // Use exact balls, not decimal overs or the rounded display rate.
        long total = Math.round((double)side.runs()*LIMIT/side.legalBalls());
        return "At "+side.runRate()+" runs per over, "+side.battingTeam()+" are projected to score about "
                +total+" runs over 20 overs if this pace holds."
                +(side.target()==null?"":" The chase ends as soon as they reach "+side.target()+".");
    }

    private String chase(boolean finished,Scorecard card) {
        if (finished) return Objects.requireNonNullElse(card.match().result(),score(side));
        if (side.target()==null) return REFUSAL;
        int needed = side.target()-side.runs(), left = LIMIT-side.legalBalls();
        if (left<=0 || needed<=0) return score(side);
        var rate = BigDecimal.valueOf(6L*needed).divide(BigDecimal.valueOf(left),2,RoundingMode.HALF_UP);
        return side.battingTeam()+" need "+needed+" runs from "+left+" balls to reach "+side.target()
                +". Required run rate: "+rate+" per over.";
    }

    private String leaders(boolean bowling) {
        var candidates = side.players().stream().filter(p -> bowling
                ? p.team().equals(side.bowlingTeam()) && (p.ballsBowled()>0 || p.wickets()>0)
                : p.team().equals(side.battingTeam()) && p.ballsFaced()>0).toList();
        if (candidates.isEmpty()) return REFUSAL;
        int best = candidates.stream().mapToInt(bowling ? Figures::wickets : Figures::batRuns).max().orElseThrow();
        var leaders = candidates.stream().filter(p -> (bowling?p.wickets():p.batRuns())==best)
                .map(Figures::name).toList();
        return String.join(", ",leaders)+(leaders.size()>1?" have ":" has ")+best+(bowling?" wickets.":" runs.");
    }

    private String boundaries() {
        var batters = side.players().stream().filter(p -> p.team().equals(side.battingTeam())).toList();
        int fours = batters.stream().mapToInt(Figures::fours).sum();
        int sixes = batters.stream().mapToInt(Figures::sixes).sum();
        return side.battingTeam()+" hit "+(fours+sixes)+" boundaries ("+fours+" fours and "+sixes+" sixes).";
    }

    private String batters() {
        String pair = side.players().stream().filter(p -> Objects.equals(side.strikerId(),p.playerId())
                || Objects.equals(side.nonStrikerId(),p.playerId())).map(p -> p.name()+" "+p.batRuns()+" ("+p.ballsFaced()+")"
                +(Objects.equals(side.strikerId(),p.playerId())?" on strike":" non-striker"))
                .collect(Collectors.joining(", "));
        return pair.isEmpty() ? REFUSAL : pair;
    }

    private static String lastBall(Scorecard card) {
        var b = card.recent().getLast();
        return "Last delivery: "+b.outcome().name().toLowerCase(Locale.ROOT).replace('_',' ')
                +". Score: "+b.runsAfter()+"/"+b.wicketsAfter()+".";
    }

    private static String overs(int balls) { return balls/6+"."+balls%6; }
}
