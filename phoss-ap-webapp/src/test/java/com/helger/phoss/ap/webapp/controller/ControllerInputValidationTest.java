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
package com.helger.phoss.ap.webapp.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.helger.phoss.ap.api.dto.OutboundS3SubmitRequest;
import com.helger.phoss.ap.core.APCoreConfig;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Unit tests for single-line and country-code input validation branches in
 * {@link OutboundController} and {@link OperationsController}.
 */
final class ControllerInputValidationTest
{
  private static final String BAD_CONTROL = "valid\ninjected";

  @Test
  void testOutboundSubmitRawValidation () throws Exception
  {
    final OutboundController aController = new OutboundController ();
    final HttpServletRequest aReq = mock (HttpServletRequest.class);

    try (final MockedStatic <APCoreConfig> aCfg = mockStatic (APCoreConfig.class))
    {
      aCfg.when (APCoreConfig::isSendingEnabled).thenReturn (true);

      // Control character in optional single-line param -> 400
      final ResponseEntity <String> aResp1 = aController.submitRawDocument ("iso6523-actorid-upis::0088:1",
                                                                            "iso6523-actorid-upis::0088:2",
                                                                            "busdox-docid-qns::doc",
                                                                            "cenbii-procid-ubl::proc",
                                                                            "AU",
                                                                            aReq,
                                                                            BAD_CONTROL,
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
      assertEquals (HttpStatus.BAD_REQUEST, aResp1.getStatusCode ());

      // Invalid c1CountryCode -> 400
      final ResponseEntity <String> aResp2 = aController.submitRawDocument ("iso6523-actorid-upis::0088:1",
                                                                            "iso6523-actorid-upis::0088:2",
                                                                            "busdox-docid-qns::doc",
                                                                            "cenbii-procid-ubl::proc",
                                                                            "INVALID",
                                                                            aReq,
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
      assertEquals (HttpStatus.BAD_REQUEST, aResp2.getStatusCode ());
    }
  }

  @Test
  void testOutboundSubmitPrebuiltSbdValidation () throws Exception
  {
    final OutboundController aController = new OutboundController ();
    final HttpServletRequest aReq = mock (HttpServletRequest.class);

    try (final MockedStatic <APCoreConfig> aCfg = mockStatic (APCoreConfig.class))
    {
      aCfg.when (APCoreConfig::isSendingEnabled).thenReturn (true);

      final ResponseEntity <String> aResp = aController.submitPrebuiltSBD (aReq, BAD_CONTROL, null, null, null, null);
      assertEquals (HttpStatus.BAD_REQUEST, aResp.getStatusCode ());
    }
  }

  @Test
  void testOutboundSubmitAutoDetectValidation () throws Exception
  {
    final OutboundController aController = new OutboundController ();
    final HttpServletRequest aReq = mock (HttpServletRequest.class);

    try (final MockedStatic <APCoreConfig> aCfg = mockStatic (APCoreConfig.class))
    {
      aCfg.when (APCoreConfig::isSendingEnabled).thenReturn (true);

      final ResponseEntity <String> aResp1 = aController.submitAutoDetect ("iso6523-actorid-upis::0088:1",
                                                                           "iso6523-actorid-upis::0088:2",
                                                                           "AU",
                                                                           aReq,
                                                                           BAD_CONTROL,
                                                                           null,
                                                                           null,
                                                                           null,
                                                                           null,
                                                                           null,
                                                                           null);
      assertEquals (HttpStatus.BAD_REQUEST, aResp1.getStatusCode ());

      final ResponseEntity <String> aResp2 = aController.submitAutoDetect ("iso6523-actorid-upis::0088:1",
                                                                           "iso6523-actorid-upis::0088:2",
                                                                           "INVALID",
                                                                           aReq,
                                                                           null,
                                                                           null,
                                                                           null,
                                                                           null,
                                                                           null,
                                                                           null,
                                                                           null);
      assertEquals (HttpStatus.BAD_REQUEST, aResp2.getStatusCode ());
    }
  }

  @Test
  void testOutboundSubmitFromS3Validation ()
  {
    final OutboundController aController = new OutboundController ();

    try (final MockedStatic <APCoreConfig> aCfg = mockStatic (APCoreConfig.class))
    {
      aCfg.when (APCoreConfig::isSendingEnabled).thenReturn (true);
      aCfg.when (APCoreConfig::isOutboundS3Enabled).thenReturn (true);

      // Control char in sbdhInstanceID
      final OutboundS3SubmitRequest aReq1 = _newBaseS3Request ();
      aReq1.setSbdhInstanceID (BAD_CONTROL);
      assertEquals (HttpStatus.BAD_REQUEST, aController.submitFromS3 (aReq1).getStatusCode ());

      // Control char in s3Bucket
      final OutboundS3SubmitRequest aReq2 = _newBaseS3Request ();
      aReq2.setS3Bucket (BAD_CONTROL);
      assertEquals (HttpStatus.BAD_REQUEST, aController.submitFromS3 (aReq2).getStatusCode ());

      // Control char in s3Key
      final OutboundS3SubmitRequest aReq3 = _newBaseS3Request ();
      aReq3.setS3Key (BAD_CONTROL);
      assertEquals (HttpStatus.BAD_REQUEST, aController.submitFromS3 (aReq3).getStatusCode ());

      // Invalid c1CountryCode
      final OutboundS3SubmitRequest aReq4 = _newBaseS3Request ();
      aReq4.setC1CountryCode ("INVALID");
      assertEquals (HttpStatus.BAD_REQUEST, aController.submitFromS3 (aReq4).getStatusCode ());
    }
  }

  private static OutboundS3SubmitRequest _newBaseS3Request ()
  {
    final OutboundS3SubmitRequest aReq = new OutboundS3SubmitRequest ();
    aReq.setSenderID ("iso6523-actorid-upis::0088:1");
    aReq.setReceiverID ("iso6523-actorid-upis::0088:2");
    aReq.setDocTypeID ("busdox-docid-qns::doc");
    aReq.setProcessID ("cenbii-procid-ubl::proc");
    aReq.setC1CountryCode ("AU");
    aReq.setS3Bucket ("my-bucket");
    aReq.setS3Key ("docs/invoice.xml");
    return aReq;
  }

  @Test
  void testOutboundStatusValidation ()
  {
    final OutboundController aController = new OutboundController ();
    assertEquals (HttpStatus.BAD_REQUEST, aController.getStatus (BAD_CONTROL, false).getStatusCode ());
    assertEquals (HttpStatus.BAD_REQUEST, aController.getStatusByID (BAD_CONTROL, false).getStatusCode ());
  }

  @Test
  void testOperationsControllerValidation ()
  {
    final OperationsController aController = new OperationsController ();
    assertEquals (HttpStatus.BAD_REQUEST, aController.getInboundPayload (BAD_CONTROL).getStatusCode ());
    assertEquals (HttpStatus.BAD_REQUEST, aController.replayInbound (BAD_CONTROL).getStatusCode ());
    assertEquals (HttpStatus.BAD_REQUEST, aController.reverifyAndForwardInbound (BAD_CONTROL).getStatusCode ());
    assertEquals (HttpStatus.BAD_REQUEST, aController.closeInbound (BAD_CONTROL, "note").getStatusCode ());
    assertEquals (HttpStatus.BAD_REQUEST, aController.getOutboundPayload (BAD_CONTROL).getStatusCode ());
    assertEquals (HttpStatus.BAD_REQUEST, aController.closeOutbound (BAD_CONTROL, "note").getStatusCode ());
    assertEquals (HttpStatus.BAD_REQUEST, aController.resetCircuitBreaker (BAD_CONTROL).getStatusCode ());
  }
}
