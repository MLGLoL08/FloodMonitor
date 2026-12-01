package com.example.floodmonitor.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.accept.FixedContentNegotiationStrategy;
import org.springframework.web.accept.HeaderContentNegotiationStrategy;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Comparator;
import java.util.List;

@Configuration
public class ApiWebConfiguration implements WebMvcConfigurer {
    private static final List<MediaType> API_TYPES = List.of(MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML);

    @Override
    public void configureContentNegotiation(ContentNegotiationConfigurer configurer) {
        configurer.strategies(List.of(new ApiHeaderNegotiation(),
                new FixedContentNegotiationStrategy(MediaType.APPLICATION_JSON)));
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCEPT);
                return true;
            }
        }).addPathPatterns("/api/v1/**");
    }

    private static class ApiHeaderNegotiation extends HeaderContentNegotiationStrategy {
        @Override
        public List<MediaType> resolveMediaTypes(NativeWebRequest request) throws HttpMediaTypeNotAcceptableException {
            List<MediaType> ranges = super.resolveMediaTypes(request);
            HttpServletRequest servletRequest = request.getNativeRequest(HttpServletRequest.class);
            if (servletRequest == null || !servletRequest.getRequestURI()
                    .startsWith(servletRequest.getContextPath() + "/api/v1/")) {
                return ranges;
            }

            double jsonQuality = qualityFor(MediaType.APPLICATION_JSON, ranges);
            double xmlQuality = qualityFor(MediaType.APPLICATION_XML, ranges);
            if (jsonQuality == 0 && xmlQuality == 0) {
                throw new HttpMediaTypeNotAcceptableException(API_TYPES);
            }
            return List.of(jsonQuality >= xmlQuality ? MediaType.APPLICATION_JSON : MediaType.APPLICATION_XML);
        }

        private double qualityFor(MediaType type, List<MediaType> ranges) {
            // A specific exclusion overrides a less specific wildcard.
            return ranges.stream().filter(range -> range.includes(type))
                    .max(Comparator.comparingInt(this::specificity).thenComparingDouble(MediaType::getQualityValue))
                    .map(MediaType::getQualityValue).orElse(0.0);
        }

        private int specificity(MediaType range) {
            if (range.isWildcardType()) {
                return 0;
            }
            return range.isWildcardSubtype() ? 1 : 2;
        }
    }
}
