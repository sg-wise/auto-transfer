package com.transferwise.autotransfer.config;

import com.transferwise.common.Profiles;
import ee.tw.jmx.DomainFilter;
import ee.tw.jmx.JmxExporterServlet;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.management.MBeanServer;

@Profile(Profiles.NOT_INTEGRATION)
@Configuration
public class ManagementConfiguration {

    public static final String MANAGEMENT_PATH = "/jmx";

    @Bean
    public ServletRegistrationBean managementServletRegistrationBean(MBeanServer server) {
        JmxExporterServlet servlet = new JmxExporterServlet(server, new DomainFilter("com.transferwise.autotransfer"));
        return new ServletRegistrationBean<>(servlet, MANAGEMENT_PATH + "/*");
    }
}