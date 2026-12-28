package com.example.lifecycle.practice;

import com.example.lifecycle.LifecycleJfrApplication;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Проверяет практические сценарии жизненного цикла на живом контексте и PostgreSQL.
 */
class PracticeScenariosTest {

    @Nested
    @SpringBootTest(
            classes = LifecycleJfrApplication.class,
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = {
            "spring.main.keep-alive=false",
            "lifecycle.demo.users=0"
    })
    @ExtendWith(OutputCaptureExtension.class)
    class DefaultRun {

        @Autowired
        private ConfigurableApplicationContext context;

        @Test
        void configurationSubclassIsInBeanDefinition(CapturedOutput output) throws Exception {
            ConfigurableListableBeanFactory factory = context.getBeanFactory();
            BeanDefinition configDefinition = factory.getBeanDefinition("dataSourceProbeConfig");
            BeanDefinition serviceDefinition = factory.getBeanDefinition("accountServiceImpl");
            Object service = context.getBean("accountServiceImpl");
            Object fromBeanMap = factory.getSingleton("accountServiceImpl");
            Object target = ((Advised) service).getTargetSource().getTarget();

            assertThat(configDefinition.getBeanClassName()).contains("DataSourceProbeConfig$$SpringCGLIB$$");
            assertThat(serviceDefinition.getBeanClassName()).endsWith("AccountServiceImpl");
            assertThat(service).isInstanceOf(Advised.class);
            assertThat(fromBeanMap).isSameAs(service);
            assertThat(service.getClass().getName()).contains("$$SpringCGLIB$$");
            assertThat(target).isNotNull();
            assertThat(target).isNotSameAs(service);
            assertThat(target.getClass().getName()).isEqualTo(
                    "com.example.lifecycle.service.impl.AccountServiceImpl");
            assertThat(output.getAll()).contains("[lifecycle] populateBean  bean=accountServiceImpl");
            assertThat(output.getAll()).contains("[lifecycle] contextReady");
        }

        @Test
        void paymentStrategyRegistryHasCardAndSbp(CapturedOutput output) {
            PaymentStrategyRegistry registry = context.getBean(PaymentStrategyRegistry.class);

            assertThat(registry.getStrategy(PaymentType.CARD)).isInstanceOf(CardPaymentStrategy.class);
            assertThat(registry.getStrategy(PaymentType.SBP)).isInstanceOf(SbpPaymentStrategy.class);
            assertThat(output.getAll()).contains(
                    "[lifecycle] postConstruct  bean=paymentStrategyRegistry");
        }
    }

    @Nested
    @SpringBootTest(
            classes = LifecycleJfrApplication.class,
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = {
            "spring.main.keep-alive=false",
            "lifecycle.demo.users=0",
            "lifecycle.practice.bpp=early"
    })
    @ExtendWith(OutputCaptureExtension.class)
    class EarlyBpp {

        @Autowired
        private ConfigurableApplicationContext context;

        @Test
        void accountServiceStaysWithoutProxy(CapturedOutput output) {
            Object service = context.getBean("accountServiceImpl");

            assertThat(service).isNotInstanceOf(Advised.class);
            assertThat(service.getClass().getName()).endsWith("AccountServiceImpl");
            assertThat(output.getAll()).contains("is not eligible for getting processed by all BeanPostProcessors");
            assertThat(output.getAll()).contains("[practice] singleton accountServiceImpl");
            assertThat(output.getAll()).contains("advised=false");
            assertThat(output.getAll()).contains("[lifecycle] audit  bean=earlyAccountAuditBeanPostProcessor");
            assertThat(output.getAll()).contains("service=AccountServiceImpl");
            assertThat(output.getAll()).contains("txActive=false");
        }
    }

    @Nested
    @SpringBootTest(
            classes = LifecycleJfrApplication.class,
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = {
            "spring.main.keep-alive=false",
            "lifecycle.demo.users=0",
            "lifecycle.practice.bpp=provider"
    })
    @ExtendWith(OutputCaptureExtension.class)
    class ProviderBpp {

        @Autowired
        private ConfigurableApplicationContext context;

        @Test
        void accountServiceKeepsProxy(CapturedOutput output) {
            Object service = context.getBean("accountServiceImpl");

            assertThat(service).isInstanceOf(Advised.class);
            assertThat(output.getAll()).contains("ObjectProvider, AccountService ещё нет");
            assertThat(output.getAll()).contains("provider=org.springframework.beans.factory.support.DefaultListableBeanFactory$DependencyObjectProvider");
            assertThat(output.getAll()).contains("[lifecycle] audit  bean=providerAccountAuditBeanPostProcessor");
            assertThat(output.getAll()).contains("service=AccountServiceImpl$$SpringCGLIB$$0");
            assertThat(output.getAll()).contains("txActive=true");
            assertThat(output.getAll()).contains("advised=true");
        }
    }

    @Nested
    @SpringBootTest(
            classes = LifecycleJfrApplication.class,
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = {
            "spring.main.keep-alive=false",
            "lifecycle.demo.users=0",
            "lifecycle.practice.constructor-load=constructor"
    })
    @ExtendWith(OutputCaptureExtension.class)
    class ConstructorLoad {

        @Test
        void findByIdFromConstructorHasNoTransaction(CapturedOutput output) {
            assertThat(output.getAll()).contains("[lifecycle] constructor-load  bean=accountServiceImpl");
            assertThat(output.getAll()).contains("txActive=false");
        }
    }

    @Nested
    @SpringBootTest(
            classes = LifecycleJfrApplication.class,
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = {
            "spring.main.keep-alive=false",
            "lifecycle.demo.users=0",
            "lifecycle.practice.constructor-load=ready"
    })
    @ExtendWith(OutputCaptureExtension.class)
    class ReadyLoad {

        @Test
        void findByIdAfterReadyHasTransaction(CapturedOutput output) {
            assertThat(output.getAll()).contains("[lifecycle] applicationReady  bean=accountReadyLoad");
            assertThat(output.getAll()).contains("txActive=true");
        }
    }

    @Nested
    @SpringBootTest(
            classes = LifecycleJfrApplication.class,
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = {
            "spring.main.keep-alive=false",
            "lifecycle.demo.users=0",
            "lifecycle.practice.value=properties",
            "payment.retry.max-attempts=7"
    })
    @ExtendWith(OutputCaptureExtension.class)
    class ValueProperties {

        @Test
        void constructorSeesBoundMaxAttempts(CapturedOutput output) {
            String log = output.getAll();
            int propertiesConstructor = log.indexOf(
                    "[lifecycle] constructor  bean=paymentRetryProperties");
            int populate = log.indexOf(
                    "[lifecycle] populateBean  bean=paymentRetryProperties");
            int setter = log.indexOf(
                    "[lifecycle] setMaxAttempts  bean=paymentRetryProperties");
            int beforeInit = log.indexOf(
                    "[lifecycle] postProcessBeforeInitialization  bean=paymentRetryProperties");
            int probeConstructor = log.indexOf(
                    "[lifecycle] constructor  bean=paymentRetryConstructorProbe");

            assertThat(propertiesConstructor).isGreaterThanOrEqualTo(0);
            assertThat(populate).isGreaterThan(propertiesConstructor);
            assertThat(setter).isGreaterThan(populate);
            assertThat(beforeInit).isGreaterThan(setter);
            assertThat(probeConstructor).isGreaterThan(beforeInit);
            assertThat(log).contains(
                    "[lifecycle] constructor  bean=paymentRetryProperties  type=PaymentRetryProperties  thread=platform  maxAttempts=3");
            assertThat(log).contains(
                    "[lifecycle] setMaxAttempts  bean=paymentRetryProperties  type=PaymentRetryProperties  thread=platform  maxAttempts=7");
            assertThat(log).contains(
                    "[lifecycle] constructor  bean=paymentRetryConstructorProbe  type=PaymentRetryConstructorProbe  thread=platform  maxAttempts=7");
        }
    }

    @Nested
    class ValueField {

        @Test
        void constructorReadsZeroAndStopsStartup() {
            SpringApplication application = new SpringApplication(LifecycleJfrApplication.class);

            assertThatThrownBy(() -> application.run(
                    "--spring.main.web-application-type=none",
                    "--spring.main.keep-alive=false",
                    "--lifecycle.demo.users=0",
                    "--lifecycle.practice.value=field"))
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .hasRootCauseMessage("Число попыток должно быть положительным");
        }
    }
}
