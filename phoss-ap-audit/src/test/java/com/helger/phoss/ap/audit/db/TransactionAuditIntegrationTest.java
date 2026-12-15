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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.peppol.sbdh.EPeppolMLSType;
import com.helger.phoss.ap.api.IInboundTransactionManager;
import com.helger.phoss.ap.api.IOutboundTransactionManager;
import com.helger.phoss.ap.api.codelist.EInboundStatus;
import com.helger.phoss.ap.api.codelist.EOutboundStatus;
import com.helger.phoss.ap.api.codelist.ESourceType;
import com.helger.phoss.ap.api.codelist.ETransactionType;
import com.helger.phoss.ap.audit.ITransactionAuditManager;
import com.helger.phoss.ap.audit.model.ITransactionAuditItem;
import com.helger.phoss.ap.db.APJdbcMetaManager;
import com.helger.scope.mgr.ScopeManager;

/**
 * H2 integration test verifying that {@link APAuditFlywayMigrator} runs cleanly with its own
 * {@code ap_audit_flyway_history} table alongside core {@code phoss-ap-db} migrations, and that
 * H2 triggers and {@link TransactionAuditManagerJdbc} capture lifecycle history and operator
 * actions.
 */
final class TransactionAuditIntegrationTest
{
  private static ITransactionAuditManager s_aAuditMgr;

  @BeforeAll
  static void initAll ()
  {
    ScopeManager.onGlobalBegin ("test-audit");
    // Initialize core phoss-ap-db (runs core Flyway V1..V9)
    APJdbcMetaManager.getInstance ();
    // Initialize standalone audit schema (runs audit Flyway V1 in ap_audit_flyway_history)
    APAuditFlywayMigrator.runFlyway ();
    s_aAuditMgr = new TransactionAuditManagerJdbc ();
  }

  @AfterAll
  static void destroyAll ()
  {
    ScopeManager.onGlobalEnd ();
  }

  private static String _uniqueID ()
  {
    return UUID.randomUUID ().toString ();
  }

  private static OffsetDateTime _now ()
  {
    return OffsetDateTime.now (ZoneOffset.UTC);
  }

  @Test
  void testTriggerLifecycleHistoryAuditingInbound ()
  {
    final IInboundTransactionManager aTxMgr = APJdbcMetaManager.getInboundTransactionMgr ();

    final String sSbdhID = _uniqueID ();
    final String sTxID = aTxMgr.create (_uniqueID (),
                                        "c2-seat",
                                        "c3-seat",
                                        "CN=test",
                                        "iso6523-actorid-upis::9915:sender",
                                        "iso6523-actorid-upis::9915:receiver",
                                        "busdox-docid-qns::urn:test:invoice",
                                        "cenbii-procid-ubl::urn:test:process",
                                        "/tmp/inbound.sbd",
                                        2048L,
                                        "hash123",
                                        _uniqueID (),
                                        _now (),
                                        sSbdhID,
                                        "AU",
                                        false,
                                        false,
                                        null,
                                        EPeppolMLSType.ALWAYS_SEND);
    assertNotNull (sTxID);

    assertTrue (aTxMgr.updateStatus (sTxID, EInboundStatus.FORWARDING).isSuccess ());
    assertTrue (aTxMgr.updateStatusAndRetry (sTxID, EInboundStatus.FORWARD_FAILED, 1, _now ().plusMinutes (10), "HTTP 503")
                      .isSuccess ());
    assertTrue (aTxMgr.updateStatusCompleted (sTxID, EInboundStatus.FORWARDED).isSuccess ());

    final ICommonsList <ITransactionAuditItem> aTimeline = s_aAuditMgr.getTimelineBySbdhInstanceID (sSbdhID);
    assertNotNull (aTimeline);
    assertEquals (3, aTimeline.size ());

    final ITransactionAuditItem aEvt1 = aTimeline.get (0);
    assertEquals (sTxID, aEvt1.getTransactionID ());
    assertEquals (sSbdhID, aEvt1.getSbdhInstanceID ());
    assertEquals ("INBOUND", aEvt1.getDirection ());
    assertEquals ("STATUS_CHANGE", aEvt1.getEventType ());
    assertEquals ("STATUS_UPDATE", aEvt1.getAction ());
    assertEquals ("received", aEvt1.getFromStatus ());
    assertEquals ("forwarding", aEvt1.getToStatus ());
    assertEquals ("SYSTEM", aEvt1.getPerformedBy ());

    final ITransactionAuditItem aEvt2 = aTimeline.get (1);
    assertEquals ("forwarding", aEvt2.getFromStatus ());
    assertEquals ("forward_failed", aEvt2.getToStatus ());
    assertEquals (Integer.valueOf (1), aEvt2.getAttemptCount ());

    final ITransactionAuditItem aEvt3 = aTimeline.get (2);
    assertEquals ("forward_failed", aEvt3.getFromStatus ());
    assertEquals ("forwarded", aEvt3.getToStatus ());
  }

  @Test
  void testTriggerLifecycleHistoryAuditingOutbound ()
  {
    final IOutboundTransactionManager aTxMgr = APJdbcMetaManager.getOutboundTransactionMgr ();

    final String sSbdhID = _uniqueID ();
    final String sTxID = aTxMgr.create (ETransactionType.BUSINESS_DOCUMENT,
                                        "iso6523-actorid-upis::9915:sender",
                                        "iso6523-actorid-upis::9915:receiver",
                                        "busdox-docid-qns::urn:test:invoice",
                                        "cenbii-procid-ubl::urn:test:process",
                                        sSbdhID,
                                        ESourceType.PAYLOAD_ONLY,
                                        "/tmp/test-outbound.sbd",
                                        1024L,
                                        "hash123",
                                        "AU",
                                        _now (),
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null);
    assertNotNull (sTxID);

    assertTrue (aTxMgr.updateStatus (sTxID, EOutboundStatus.SENDING).isSuccess ());
    assertTrue (aTxMgr.updateStatusCompleted (sTxID, EOutboundStatus.SENT).isSuccess ());

    final ICommonsList <ITransactionAuditItem> aTimeline = s_aAuditMgr.getTimelineBySbdhInstanceID (sSbdhID);
    assertNotNull (aTimeline);
    assertEquals (2, aTimeline.size ());
    assertEquals ("pending", aTimeline.get (0).getFromStatus ());
    assertEquals ("sending", aTimeline.get (0).getToStatus ());
    assertEquals ("sending", aTimeline.get (1).getFromStatus ());
    assertEquals ("sent", aTimeline.get (1).getToStatus ());
  }

  @Test
  void testOperatorActionAuditingAndReplayCounts ()
  {
    final String sSbdhID = _uniqueID ();
    final String sTxID = _uniqueID ();

    assertTrue (s_aAuditMgr.recordAudit (sTxID,
                                         sSbdhID,
                                         "INBOUND",
                                         "OPERATOR_ACTION",
                                         "REPLAY_INBOUND",
                                         "forward_failed",
                                         "pending",
                                         Integer.valueOf (1),
                                         "operator-deepesh@peppol.gov.au",
                                         "Triggered replay after endpoint recovery")
                           .isSuccess ());

    final ICommonsList <ITransactionAuditItem> aTimeline = s_aAuditMgr.getTimelineBySbdhInstanceID (sSbdhID);
    assertNotNull (aTimeline);
    assertEquals (1, aTimeline.size ());

    final ITransactionAuditItem aItem = aTimeline.getFirstOrNull ();
    assertNotNull (aItem);
    assertEquals (sTxID, aItem.getTransactionID ());
    assertEquals (sSbdhID, aItem.getSbdhInstanceID ());
    assertEquals ("OPERATOR_ACTION", aItem.getEventType ());
    assertEquals ("REPLAY_INBOUND", aItem.getAction ());
    assertEquals ("operator-deepesh@peppol.gov.au", aItem.getPerformedBy ());
    assertEquals ("Triggered replay after endpoint recovery", aItem.getDetails ());

    final ICommonsMap <String, Integer> aReplayCounts = s_aAuditMgr.getReplayCountsBySbdhInstanceID ();
    assertEquals (Integer.valueOf (1), aReplayCounts.get (sSbdhID));
  }
}
