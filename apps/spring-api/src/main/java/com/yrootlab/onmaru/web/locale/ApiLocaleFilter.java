package com.yrootlab.onmaru.web.locale;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/** Captures the requested locale without claiming that response data is translated. */
@Component
public final class ApiLocaleFilter extends OncePerRequestFilter {
    public static final String ATTRIBUTE = ApiLocaleFilter.class.getName() + ".requestedLocale";
    private static final List<Locale> SUPPORTED = List.of(
            Locale.KOREAN, Locale.ENGLISH, Locale.JAPANESE, Locale.SIMPLIFIED_CHINESE);

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        String locale = resolve(request.getParameter("locale"), request.getHeader("Accept-Language"));
        request.setAttribute(ATTRIBUTE, locale);
        // Existing public content endpoints use BCP-47 language instead of locale.
        if (request.getParameter("language") == null && !"ko".equals(locale)) {
            String language = switch (locale) {
                case "en" -> "en-US";
                case "ja" -> "ja-JP";
                case "zh" -> "zh-CN";
                default -> "ko-KR";
            };
            var wrapper = new jakarta.servlet.http.HttpServletRequestWrapper(request) {
                @Override public String getParameter(String name) {
                    return "language".equals(name) ? language : super.getParameter(name);
                }
                @Override public String[] getParameterValues(String name) {
                    return "language".equals(name) ? new String[]{language} : super.getParameterValues(name);
                }
                @Override public java.util.Map<String, String[]> getParameterMap() {
                    var params = new java.util.HashMap<>(super.getParameterMap());
                    params.put("language", new String[]{language});
                    return java.util.Collections.unmodifiableMap(params);
                }
                @Override public java.util.Enumeration<String> getParameterNames() {
                    return java.util.Collections.enumeration(getParameterMap().keySet());
                }
            };
            chain.doFilter(wrapper, response);
            return;
        }
        chain.doFilter(request, response);
    }

    static String resolve(String query, String header) {
        if (query != null && !query.isBlank()) {
            String language = Locale.forLanguageTag(query).getLanguage();
            return SUPPORTED.stream().map(Locale::getLanguage).filter(language::equals)
                    .findFirst().orElse("ko");
        }
        if (header != null && !header.isBlank()) {
            try {
                Locale matched = Locale.lookup(Locale.LanguageRange.parse(header), SUPPORTED);
                if (matched != null) return matched.getLanguage();
            } catch (IllegalArgumentException ignored) {
                // Malformed optional language preferences retain the Korean fallback.
            }
        }
        return "ko";
    }
}
