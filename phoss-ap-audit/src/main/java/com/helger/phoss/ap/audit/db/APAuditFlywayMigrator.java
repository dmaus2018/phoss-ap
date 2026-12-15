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
package com.helger.phoss.ap.audit.db;

import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.migration.JavaMigration;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.config.IConfig;
import com.helger.db.flyway.FlywayConfiguration;
import com.helger.db.flyway.FlywayMigrationRunner;
import com.helger.phoss.ap.api.config.APConfigProvider;
import com.helger.phoss.ap.db.APJdbcMetaManager;
import com.helger.phoss.ap.db.config.APFlywayConfigurationBuilder;
import com.helger.phoss.ap.db.config.APJdbcConfiguration;

/**
 * Utility class for running Flyway migrations for the standalone {@code phoss-ap-audit} module.
 * Uses a dedicated Flyway history table ({@value #AUDIT_FLYWAY_HISTORY_TABLE}) so audit migrations
 * are completely independent of and never clash with upstream core {@code phoss-ap} migrations.
 *
 * @author Philip Helger
 */
public final class APAuditFlywayMigrator
{
  /**
   * Dedicated Flyway history table for audit migrations, independent of the core
   * {@code flyway_schema_history} table.
   */
  public static final String AUDIT_FLYWAY_HISTORY_TABLE = "ap_audit_flyway_history";

  private static final Logger LOGGER = LoggerFactory.getLogger (APAuditFlywayMigrator.class);

  private APAuditFlywayMigrator ()
  {}

  /**
   * Run Flyway migrations for {@code phoss-ap-audit} using the active JDBC and Flyway configuration
   * from {@link APJdbcMetaManager}. Must be invoked after {@link APJdbcMetaManager} has been
   * initialized so that {@code inbound_transaction} and {@code outbound_transaction} exist.
   */
  public static void runFlyway ()
  {
    final APJdbcConfiguration aJdbcConfig = APJdbcMetaManager.getJdbcConfig ();
    final IConfig aConfig = APConfigProvider.getConfig ();
    runFlyway (aJdbcConfig, aConfig);
  }

  /**
   * Run Flyway migrations for {@code phoss-ap-audit} using the provided JDBC and configuration.
   *
   * @param aJdbcConfig
   *        The JDBC configuration. May not be <code>null</code>.
   * @param aConfig
   *        The configuration source for Flyway properties. May not be <code>null</code>.
   */
  public static void runFlyway (@NonNull final APJdbcConfiguration aJdbcConfig, @NonNull final IConfig aConfig)
  {
    final FlywayConfiguration aFlywayCfg = new APFlywayConfigurationBuilder (aConfig, aJdbcConfig).build ();
    if (!aFlywayCfg.isFlywayEnabled ())
    {
      LOGGER.info ("Audit Flyway migration is disabled via configuration");
      return;
    }

    final String sAuditLocation = "db/phoss-ap-flyway-audit-" + aJdbcConfig.getJdbcDatabaseSystemType ().getID ();
    final FlywayConfiguration aAuditFlywayCfg = FlywayConfiguration.builder (aFlywayCfg)
                                                                   .historyTable (AUDIT_FLYWAY_HISTORY_TABLE)
                                                                   .build ();
    LOGGER.info ("Running audit Flyway migrations from '" +
                 sAuditLocation +
                 "' using history table '" +
                 AUDIT_FLYWAY_HISTORY_TABLE +
                 "'");
    FlywayMigrationRunner.runFlyway (aJdbcConfig,
                                     aAuditFlywayCfg,
                                     sAuditLocation,
                                     (JavaMigration []) null,
                                     (Callback []) null);
  }
}
