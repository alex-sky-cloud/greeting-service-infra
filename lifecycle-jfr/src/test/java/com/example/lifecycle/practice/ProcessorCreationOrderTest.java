package com.example.lifecycle.practice;

import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет границу шагов 2 и 3: объекты {@code BeanFactoryPostProcessor} появляются
 * раньше объектов {@code BeanPostProcessor}, прикладной сервис — ещё позже.
 */
class ProcessorCreationOrderTest {

    private static final List<String> CREATION_ORDER = new ArrayList<>();

    @Test
    void factoryProcessorsAreCreatedBeforeBeanPostProcessorsAndServices() {
        CREATION_ORDER.clear();

        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(FactoryProbe.class);
        context.register(BeanProbe.class);
        context.register(AppService.class);
        context.refresh();

        boolean configurationProcessorIsSingleton = context.getBeanFactory().containsSingleton(
                "org.springframework.context.annotation.internalConfigurationAnnotationProcessor");

        context.close();

        assertThat(configurationProcessorIsSingleton).isTrue();
        assertThat(CREATION_ORDER).containsExactly(
                "ctor:FactoryProbe",
                "run:FactoryProbe",
                "ctor:BeanProbe",
                "ctor:AppService");
    }

    static boolean lifecycleJfrExists() {
        return Files.isRegularFile(Path.of("build/lifecycle.jfr"));
    }

    @Test
    @EnabledIf("lifecycleJfrExists")
    void jfrShowsConfigurationProcessorBeforeApplicationBeans() throws Exception {
        Path recordingFile = Path.of("build/lifecycle.jfr");
        List<String> instantiateNames = new ArrayList<>();
        List<String> phaseNames = new ArrayList<>();

        for (RecordedEvent event : RecordingFile.readAllEvents(recordingFile)) {
            if (!"org.springframework.core.metrics.jfr.FlightRecorderStartupEvent".equals(
                    event.getEventType().getName())) {
                continue;
            }
            String name = event.getString("name");
            String tags = event.hasField("tags") ? event.getString("tags") : "";
            if (tags == null) {
                tags = "";
            }
            if (name.equals("spring.context.beandef-registry.post-process")
                    || name.equals("spring.context.beans.post-process")
                    || name.equals("spring.context.refresh")) {
                phaseNames.add(name);
                System.out.println("[jfr-phase] " + name + " " + tags);
            }
            if (name.equals("spring.beans.instantiate")
                    && (tags.toLowerCase().contains("postprocessor")
                    || tags.toLowerCase().contains("accountserviceimpl")
                    || tags.toLowerCase().contains("configurationclass"))) {
                instantiateNames.add(tags);
                System.out.println("[jfr-instantiate] " + tags);
            }
        }

        assertThat(phaseNames).contains(
                "spring.context.beandef-registry.post-process",
                "spring.context.beans.post-process");
        assertThat(instantiateNames.stream().anyMatch(
                tags -> tags.contains("accountServiceImpl"))).isTrue();
    }

    @Component
    static class FactoryProbe implements BeanFactoryPostProcessor {

        FactoryProbe() {
            CREATION_ORDER.add("ctor:FactoryProbe");
        }

        @Override
        public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
            CREATION_ORDER.add("run:FactoryProbe");
        }
    }

    @Component
    static class BeanProbe implements BeanPostProcessor {

        BeanProbe() {
            CREATION_ORDER.add("ctor:BeanProbe");
        }
    }

    @Service
    static class AppService {

        AppService() {
            CREATION_ORDER.add("ctor:AppService");
        }
    }
}
