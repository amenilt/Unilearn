package com.unilearn.platform.gateway.loadbalancer;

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
 * Affiche dans la console l'instance choisie par le load balancer pour chaque requete :
 *   [LB] route=ms4-forum-api GET /api/questions/hello -> http://192.168.1.10:8094
 * Permet d'observer l'algorithme utilise (Round Robin, Random, Weighted).
 */
@Component
public class LoadBalancerLoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(LoadBalancerLoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        Route route = exchange.getAttribute(GATEWAY_ROUTE_ATTR);
        URI target = exchange.getAttribute(GATEWAY_REQUEST_URL_ATTR);
        if (route != null && target != null && "lb".equals(route.getUri().getScheme())) {
            log.info("[LB] route={} {} {} -> {}://{}:{}",
                    route.getId(),
                    exchange.getRequest().getMethod(),
                    exchange.getRequest().getURI().getPath(),
                    target.getScheme(), target.getHost(), target.getPort());
        }
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        // juste apres le filtre qui choisit l'instance (ReactiveLoadBalancerClientFilter)
        return ReactiveLoadBalancerClientFilter.LOAD_BALANCER_CLIENT_FILTER_ORDER + 1;
    }
}
