package com.medicore.delivery.controller;

import com.medicore.delivery.exception.DeliveryNotFoundException;
import com.medicore.delivery.exception.GlobalExceptionHandler;
import com.medicore.delivery.service.DeliveryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DeliveryControllerTest {
  private DeliveryService service;
  private MockMvc mockMvc;
  private LocalValidatorFactoryBean validator;

  @BeforeEach
  void setUp() {
    service = mock(DeliveryService.class);
    validator = new LocalValidatorFactoryBean();
    validator.afterPropertiesSet();
    mockMvc =
        MockMvcBuilders.standaloneSetup(new DeliveryController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .setValidator(validator)
            .build();
  }

  @AfterEach
  void tearDown() {
    validator.destroy();
  }

  @Test
  void mapsUnknownStatusToBadRequest() throws Exception {
    when(service.status(5L, "OUT_FOR_DELIVERY"))
        .thenThrow(new IllegalArgumentException("Invalid status"));

    mockMvc
        .perform(patch("/api/deliveries/5/status").param("value", "OUT_FOR_DELIVERY"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid status"));
  }

  @Test
  void mapsMissingDeliveryToNotFound() throws Exception {
    when(service.find(404L)).thenThrow(new DeliveryNotFoundException("Delivery not found"));

    mockMvc
        .perform(get("/api/deliveries/404"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("Delivery not found"));
  }

  @Test
  void rejectsNonPositiveOrderIdDuringCreation() throws Exception {
    mockMvc
        .perform(
            post("/api/deliveries")
                .contentType("application/json")
                .content("{\"orderId\":0,\"address\":\"42 Example Street\"}"))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(service);
  }
}
