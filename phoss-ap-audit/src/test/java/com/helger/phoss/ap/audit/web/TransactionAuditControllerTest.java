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
package com.helger.phoss.ap.audit.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.phoss.ap.api.IInboundTransactionManager;
import com.helger.phoss.ap.api.IOutboundTransactionManager;
import com.helger.phoss.ap.api.model.IInboundTransaction;
import com.helger.phoss.ap.api.model.IOutboundTransaction;
import com.helger.phoss.ap.audit.ITransactionAuditManager;
import com.helger.phoss.ap.audit.dto.TransactionTimelineResponse;
import com.helger.phoss.ap.audit.model.ITransactionAuditItem;
import com.helger.phoss.ap.db.APJdbcMetaManager;

/**
 * Unit tests for {@link TransactionAuditController}.
 */
final class TransactionAuditControllerTest
{
  @Test
  void testGetInboundReplayedSummary ()
  {
    final ITransactionAuditManager aAuditMgr = mock (ITransactionAuditManager.class);
    final ICommonsMap <String, Integer> aCounts = new CommonsHashMap <> ();
    aCounts.put ("sbdh-1", Integer.valueOf (2));
    when (aAuditMgr.getReplayCountsBySbdhInstanceID ()).thenReturn (aCounts);

    final TransactionAuditController aController = new TransactionAuditController (aAuditMgr);
    final ResponseEntity <Map <String, Integer>> aResp = aController.getInboundReplayedSummary ();
    assertEquals (HttpStatus.OK, aResp.getStatusCode ());
    assertNotNull (aResp.getBody ());
    assertEquals (Integer.valueOf (2), aResp.getBody ().get ("sbdh-1"));
  }

  @Test
  void testGetInboundTimelineNotFound ()
  {
    try (final MockedStatic <APJdbcMetaManager> aMock = mockStatic (APJdbcMetaManager.class))
    {
      final IInboundTransactionManager aTxMgr = mock (IInboundTransactionManager.class);
      when (aTxMgr.getBySbdhInstanceIDIncludingArchive ("missing-id")).thenReturn (null);
      aMock.when (APJdbcMetaManager::getInboundTransactionMgr).thenReturn (aTxMgr);

      final ITransactionAuditManager aAuditMgr = mock (ITransactionAuditManager.class);
      when (aAuditMgr.getTimelineBySbdhInstanceID ("missing-id")).thenReturn (new CommonsArrayList <> ());

      final TransactionAuditController aController = new TransactionAuditController (aAuditMgr);
      final ResponseEntity <TransactionTimelineResponse> aResp = aController.getInboundTimeline ("missing-id");
      assertEquals (HttpStatus.NOT_FOUND, aResp.getStatusCode ());
    }
  }

  @Test
  void testGetInboundTimelineSuccess ()
  {
    try (final MockedStatic <APJdbcMetaManager> aMock = mockStatic (APJdbcMetaManager.class))
    {
      final IInboundTransactionManager aTxMgr = mock (IInboundTransactionManager.class);
      final IInboundTransaction aTx = mock (IInboundTransaction.class);
      when (aTxMgr.getBySbdhInstanceIDIncludingArchive ("tx-123")).thenReturn (aTx);
      aMock.when (APJdbcMetaManager::getInboundTransactionMgr).thenReturn (aTxMgr);

      final ITransactionAuditManager aAuditMgr = mock (ITransactionAuditManager.class);
      final ITransactionAuditItem aItem = mock (ITransactionAuditItem.class);
      when (Long.valueOf (aItem.getID ())).thenReturn (Long.valueOf (1L));
      when (aItem.getTransactionID ()).thenReturn ("tx-uuid");
      when (aItem.getSbdhInstanceID ()).thenReturn ("tx-123");
      when (aItem.getDirection ()).thenReturn ("INBOUND");
      when (aItem.getEventType ()).thenReturn ("OPERATOR_ACTION");
      when (aItem.getAction ()).thenReturn ("REPLAY_INBOUND");
      when (aItem.getPerformedBy ()).thenReturn ("operator@agency.gov.au");
      when (aAuditMgr.getTimelineBySbdhInstanceID ("tx-123")).thenReturn (new CommonsArrayList <> (aItem));

      final TransactionAuditController aController = new TransactionAuditController (aAuditMgr);
      final ResponseEntity <TransactionTimelineResponse> aResp = aController.getInboundTimeline ("tx-123");
      assertEquals (HttpStatus.OK, aResp.getStatusCode ());
      assertNotNull (aResp.getBody ());
      assertEquals ("tx-123", aResp.getBody ().getSbdhInstanceID ());
      assertEquals ("INBOUND", aResp.getBody ().getDirection ());
      assertTrue (aResp.getBody ().isReplayed ());
      assertEquals (1, aResp.getBody ().getReplayCount ());
      assertEquals (1, aResp.getBody ().getEvents ().size ());
      assertEquals ("OPERATOR_ACTION", aResp.getBody ().getEvents ().get (0).getEventType ());
      assertEquals ("operator@agency.gov.au", aResp.getBody ().getEvents ().get (0).getPerformedBy ());
    }
  }

  @Test
  void testGetOutboundTimelineNotFound ()
  {
    try (final MockedStatic <APJdbcMetaManager> aMock = mockStatic (APJdbcMetaManager.class))
    {
      final IOutboundTransactionManager aTxMgr = mock (IOutboundTransactionManager.class);
      when (aTxMgr.getBySbdhInstanceIDIncludingArchive ("missing-id")).thenReturn (null);
      aMock.when (APJdbcMetaManager::getOutboundTransactionMgr).thenReturn (aTxMgr);

      final ITransactionAuditManager aAuditMgr = mock (ITransactionAuditManager.class);
      when (aAuditMgr.getTimelineBySbdhInstanceID ("missing-id")).thenReturn (null);

      final TransactionAuditController aController = new TransactionAuditController (aAuditMgr);
      final ResponseEntity <TransactionTimelineResponse> aResp = aController.getOutboundTimeline ("missing-id");
      assertEquals (HttpStatus.NOT_FOUND, aResp.getStatusCode ());
    }
  }

  @Test
  void testGetOutboundTimelineSuccess ()
  {
    try (final MockedStatic <APJdbcMetaManager> aMock = mockStatic (APJdbcMetaManager.class))
    {
      final IOutboundTransactionManager aTxMgr = mock (IOutboundTransactionManager.class);
      final IOutboundTransaction aTx = mock (IOutboundTransaction.class);
      when (aTxMgr.getBySbdhInstanceIDIncludingArchive ("out-123")).thenReturn (aTx);
      aMock.when (APJdbcMetaManager::getOutboundTransactionMgr).thenReturn (aTxMgr);

      final ITransactionAuditManager aAuditMgr = mock (ITransactionAuditManager.class);
      final ITransactionAuditItem aItem = mock (ITransactionAuditItem.class);
      when (Long.valueOf (aItem.getID ())).thenReturn (Long.valueOf (2L));
      when (aItem.getTransactionID ()).thenReturn ("out-uuid");
      when (aItem.getSbdhInstanceID ()).thenReturn ("out-123");
      when (aItem.getDirection ()).thenReturn ("OUTBOUND");
      when (aItem.getEventType ()).thenReturn ("STATUS_CHANGE");
      when (aItem.getAction ()).thenReturn ("STATUS_UPDATE");
      when (aItem.getFromStatus ()).thenReturn ("pending");
      when (aItem.getToStatus ()).thenReturn ("sent");
      when (aAuditMgr.getTimelineBySbdhInstanceID ("out-123")).thenReturn (new CommonsArrayList <> (aItem));

      final TransactionAuditController aController = new TransactionAuditController (aAuditMgr);
      final ResponseEntity <TransactionTimelineResponse> aResp = aController.getOutboundTimeline ("out-123");
      assertEquals (HttpStatus.OK, aResp.getStatusCode ());
      assertNotNull (aResp.getBody ());
      assertEquals ("out-123", aResp.getBody ().getSbdhInstanceID ());
      assertEquals ("OUTBOUND", aResp.getBody ().getDirection ());
      assertEquals (1, aResp.getBody ().getEvents ().size ());
      assertEquals ("STATUS_CHANGE", aResp.getBody ().getEvents ().get (0).getEventType ());
    }
  }
}
