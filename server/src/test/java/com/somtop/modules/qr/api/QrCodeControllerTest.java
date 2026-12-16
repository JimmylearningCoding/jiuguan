package com.somtop.modules.qr.api;

import com.somtop.modules.qr.application.QrCodeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QrCodeControllerTest {
    @Mock QrCodeService qr;
    @InjectMocks QrCodeController controller;

    @Test
    void seatImageGetIsReadOnly() {
        byte[] png = new byte[]{1, 2, 3};
        when(qr.seatPng(11L, 2)).thenReturn(png);

        ResponseEntity<byte[]> response = controller.seat(11L, 2, "release");

        assertEquals(200, response.getStatusCode().value());
        assertArrayEquals(png, response.getBody());
        verify(qr).seatPng(11L, 2);
        verify(qr, never()).ensureSeatCode(anyLong(), anyInt(), any());
    }

    @Test
    void seatRegenerationUsesExplicitWriteEndpoint() {
        when(qr.ensureSeatCode(11L, 2, "release")).thenReturn("https://huc.example.test/?storeId=11&roomId=7&seatNo=2");

        var result = controller.generateSeat(11L, 2, "release");

        assertEquals(0, result.code());
        assertEquals("https://huc.example.test/?storeId=11&roomId=7&seatNo=2", result.data().get("url"));
        verify(qr).ensureSeatCode(11L, 2, "release");
    }
}
