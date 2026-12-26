package bot;

import module chariot;
import module java.base;

record Rules(List<Rule> rules) {

    record Rule(BiPredicate<Event.ChallengeCreatedEvent, Map<String, GameState>> cond, String msg, Enums.DeclineReason reason) {}

    static Rules defaultRules() {
        return new Rules(List.of(
            new Rule((e,_) -> ! e.challenge().players().challengerOpt().isPresent(), "No challenger", Enums.DeclineReason.generic),
            new Rule((e,_) -> e.challenge().gameType().rated(), "Rated", Enums.DeclineReason.casual),
            new Rule((e, _) -> checkBadSpeed(e.challenge().gameType().timeControl()), "Too fast or too slow time control", Enums.DeclineReason.timeControl),
            new Rule((e,_) -> e.challenge().gameType().variant() != Variant.Basic.standard, "Variant", Enums.DeclineReason.standard),
            new Rule((_, games) -> games.size() >= 4, "Too many games", Enums.DeclineReason.later),
            new Rule((e, games) -> (! (e.rematchOf() instanceof Some))
                && games.containsKey(e.challenge().players().challengerOpt().map(p -> p.user().id()).orElse("")), "Existing game", Enums.DeclineReason.later)
            ));
    }

    static boolean checkBadSpeed(TimeControl tc) {
        if (tc instanceof Unlimited ||
                (tc.speed() == Enums.Speed.correspondence || tc.speed() == Enums.Speed.ultraBullet)) {
            return true;
        }
        RealTime rt = (RealTime) tc;
        long minutes = rt.initial().toMinutes();

        return minutes < 1L || minutes > 30L || rt.increment().toSeconds() > 60L;
    }

    Opt<Runnable> decliner(Event.ChallengeCreatedEvent event, Map<String, GameState> games, ClientAuth client, Logger LOGGER) {
        return rules().stream()
            .filter(r -> r.cond().test(event, games))
            .map(rule -> Opt.<Runnable>of(() -> {
                LOGGER.info(() -> "Declined %s\n%s - %s - DeclineReason/'want instead': %s".formatted(
                            event,
                            rule.msg(),
                            event.challenge().players().challengerOpt().map(p -> p.user().name()).orElse("<none>"),
                            rule.reason()));
                client.challenges().declineChallenge(event.id(), rule.reason());
            }))
            .findFirst()
            .orElse(Opt.empty());
    }
}
