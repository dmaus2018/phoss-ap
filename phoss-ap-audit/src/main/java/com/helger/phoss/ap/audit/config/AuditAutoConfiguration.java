/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.phoss.ap.audit.config;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.helger.phoss.ap.audit.ITransactionAuditManager;
import com.helger.phoss.ap.audit.db.APAuditFlywayMigrator;
import com.helger.phoss.ap.audit.db.TransactionAuditManagerJdbc;
import com.helger.phoss.ap.audit.web.OperationsAuditInterceptor;
import com.helger.phoss.ap.audit.web.TransactionAuditController;

/**
 * Spring Boot auto-configuration for the standalone {@code phoss-ap-audit} module.
 * <p>
 * Automatically wires the JDBC audit manager, runs the dedicated {@code ap_audit_flyway_history}
 * migrations once the application is ready (after {@code APJdbcMetaManager} has initialized the
 * core schema), registers the timeline/summary REST controller, and installs the operator audit
 * MVC interceptor.
 * <p>
 * Can be disabled via {@code phossap.audit.enabled=false}.
 *
 * @author Philip Helger
 */
@AutoConfiguration
@ConditionalOnProperty (name = "phossap.audit.enabled", havingValue = "true", matchIfMissing = true)
public class AuditAutoConfiguration
{
  private static final Logger LOGGER = LoggerFactory.getLogger (AuditAutoConfiguration.class);

  @Bean
  @ConditionalOnMissingBean
  public ITransactionAuditManager transactionAuditManager ()
  {
    return new TransactionAuditManagerJdbc ();
  }

  @EventListener (ApplicationReadyEvent.class)
  public void onApplicationReady ()
  {
    LOGGER.info ("Initializing phoss-ap-audit database schema via dedicated Flyway history table");
    APAuditFlywayMigrator.runFlyway ();
  }

  @Bean
  @ConditionalOnWebApplication (type = ConditionalOnWebApplication.Type.SERVLET)
  @ConditionalOnClass (WebMvcConfigurer.class)
  @ConditionalOnMissingBean
  public TransactionAuditController transactionAuditController (@NonNull final ITransactionAuditManager aAuditMgr)
  {
    return new TransactionAuditController (aAuditMgr);
  }

  @Bean
  @ConditionalOnWebApplication (type = ConditionalOnWebApplication.Type.SERVLET)
  @ConditionalOnClass (WebMvcConfigurer.class)
  @ConditionalOnMissingBean
  public OperationsAuditInterceptor operationsAuditInterceptor (@NonNull final ITransactionAuditManager aAuditMgr)
  {
    return new OperationsAuditInterceptor (aAuditMgr);
  }

  @Bean
  @ConditionalOnWebApplication (type = ConditionalOnWebApplication.Type.SERVLET)
  @ConditionalOnClass (WebMvcConfigurer.class)
  public WebMvcConfigurer auditWebMvcConfigurer (@NonNull final OperationsAuditInterceptor aInterceptor)
  {
    return new WebMvcConfigurer ()
    {
      @Override
      public void addInterceptors (@NonNull final InterceptorRegistry aRegistry)
      {
        aRegistry.addInterceptor (aInterceptor).addPathPatterns ("/api/ops/**");
      }
    };
  }
}
