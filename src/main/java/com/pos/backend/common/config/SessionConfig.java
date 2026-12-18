package com.pos.backend.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.web.session.HttpSessionEventPublisher;

@Configuration
public class SessionConfig {

    // කවුද දැන් login වෙලා ඉන්නේ, ඒ sessions මොනවද කියලා track කරන register එක (memory එකේ)
    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    // Session එකක් ඉවර වෙද්දී (timeout/logout) registry එකට දැනුම් දෙනවා.
    // මේක නැත්නම් ඉවර වුණු session එකත් "ඉන්නවා" කියලා registry එක හිතනවා
    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }
}