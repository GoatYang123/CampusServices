/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.MultipartConfigElement
 *  org.springframework.boot.web.servlet.MultipartConfigFactory
 *  org.springframework.context.annotation.Bean
 *  org.springframework.context.annotation.Configuration
 *  org.springframework.util.unit.DataSize
 */
package campus.melody.web;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

@Configuration
public class UploadConfiguration {
    @Bean
    public MultipartConfigElement multipartConfigElement() {
        MultipartConfigFactory multipartConfigFactory = new MultipartConfigFactory();
        multipartConfigFactory.setMaxFileSize(DataSize.ofBytes((long)0x6400000L));
        multipartConfigFactory.setMaxRequestSize(DataSize.ofBytes((long)0x6500000L));
        return multipartConfigFactory.createMultipartConfig();
    }
}
