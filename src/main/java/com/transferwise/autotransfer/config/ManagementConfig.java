package com.transferwise.autotransfer.config;

import ee.tw.jmx.DomainFilter;
import ee.tw.jmx.JmxExporterServlet;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.management.MBeanServer;

@Configuration
public class ManagementConfig {

    public static final String MANAGEMENT_PATH = "/jmx";

    @Bean
    public ServletRegistrationBean managementServletRegistrationBean(MBeanServer server) {
        JmxExporterServlet servlet = new JmxExporterServlet(server, new DomainFilter("com.transferwise.autotransfer"));
        return new ServletRegistrationBean<>(servlet, MANAGEMENT_PATH + "/*");
    }
}
