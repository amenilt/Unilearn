package tn.esprit.unilearn.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.ReactiveLoadBalancerClientFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;

import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR;
import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR;

/**
 * Partie 3 - Question 2 : affiche dans la console, pour chaque requete, la route utilisee
 * et l'INSTANCE choisie par le load balancer. Plus lisible que les logs DEBUG bruts pour
 * observer l'algorithme (Round Robin : 8085, 8095, 8085, 8095... / Random : ordre aleatoire).
 */
@Component
public class LoadBalancerLogFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger("UNILEARN-LB");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        Route route = exchange.getAttribute(GATEWAY_ROUTE_ATTR);
        URI target = exchange.getAttribute(GATEWAY_REQUEST_URL_ATTR);
        if (route != null && target != null) {
            log.info("{} {} -> route={} -> instance {}:{}",
                    exchange.getRequest().getMethod(), exchange.getRequest().getURI().getPath(),
                    route.getId(), target.getHost(), target.getPort());
        }
        return chain.filter(exchange);
    }

    /** Juste apres le filtre du load balancer, qui remplace lb://service par host:port. */
    @Override
    public int getOrder() {
        return ReactiveLoadBalancerClientFilter.LOAD_BALANCER_CLIENT_FILTER_ORDER + 1;
    }
}
