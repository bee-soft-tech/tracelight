package io.beesofttech.tracelight.demolib;

import io.beesofttech.tracelight.Trace;
import io.beesofttech.tracelight.Tracelight;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

/**
 * Demo-only: stands in for a third-party library shipped as a JAR that bakes in its own
 * {@code @Trace} entrypoint and happens to use Reactor internally. The consumer (the demo app)
 * cannot rewrite this annotation to {@code @TracePoint}, and calls {@link #award} from inside its
 * own {@code @Trace} request flow — so this trace must nest into that flow, not start a separate
 * root.
 *
 * <p>This module depends only on {@code tracelight-core} (the API), never on an engine/starter, so
 * the annotation and {@link Tracelight} calls are <b>inert no-ops</b> until a host app enables
 * Tracelight ({@code tracelight.enabled=true}) with an adapter on the classpath — a library can
 * instrument itself without imposing the engine on the apps that use it.
 *
 * <p>The reactive pipeline is blocked in place (no {@code subscribeOn}/{@code publishOn}), so the
 * nested context stays on the servlet thread and the operator hits chain under
 * {@code loyalty-points} — even though the demo app is pure servlet MVC with no reactive context
 * propagation. (A scheduler hop here would lose the context in a servlet-only app; see the README.)
 */
@Service
public class LoyaltyService {

    @Trace("loyalty-points")
    public int award(double amount, boolean premium) {
        Integer points = Flux.just(amount)
                .doOnNext(a -> Tracelight.hit("check-tier"))
                .map(a -> (int) (premium ? a / 10 : a / 20))
                .doOnNext(p -> Tracelight.hit(premium ? "premium-bonus" : "base-accrual"))
                .map(p -> premium ? p * 2 : p)
                .doOnNext(p -> Tracelight.hit("accrue"))
                .blockLast();
        return points == null ? 0 : points;
    }
}
