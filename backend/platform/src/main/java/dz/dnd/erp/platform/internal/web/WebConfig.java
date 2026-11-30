package dz.dnd.erp.platform.internal.web;

import java.util.List;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

@Configuration(proxyBeanMethods = false)
class WebConfig {

  /** French by default, Arabic and English supported (Accept-Language header). */
  @Bean
  LocaleResolver localeResolver() {
    AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
    resolver.setSupportedLocales(List.of(Locale.FRENCH, Locale.forLanguageTag("ar"), Locale.ENGLISH));
    resolver.setDefaultLocale(Locale.FRENCH);
    return resolver;
  }
}
