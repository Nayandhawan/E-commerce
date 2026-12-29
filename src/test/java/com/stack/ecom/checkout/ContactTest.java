package com.stack.ecom.checkout;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ContactTest extends ShopTestSupport {

    /** Each test uses its own address, because messages are limited per address. */
    private ResultActions send(String from, String email, String message) throws Exception {
        return mvc.perform(json(post("/api/contact"), "{\"name\":\"Asha\",\"email\":\"%s\",\"message\":\"%s\"}".formatted(email, message))
                .with(request -> { request.setRemoteAddr(from); return request; }));
    }

    @Test
    void visitorsCanSendAMessage() throws Exception {
        when(emailService.sendContactMessage(any(), any(), any())).thenReturn(true);
        send("10.0.0.1", "asha@example.com", "Where is my order?").andExpect(status().isNoContent());
        verify(emailService).sendContactMessage("Asha", "asha@example.com", "Where is my order?");
    }

    @Test
    void aFailedEmailIsNotReportedAsSent() throws Exception {
        when(emailService.sendContactMessage(any(), any(), any())).thenReturn(false);
        send("10.0.0.2", "asha@example.com", "Hello").andExpect(status().isServiceUnavailable());
    }

    @Test
    void badMessagesAreRefused() throws Exception {
        send("10.0.0.3", "not-an-email", "Hello").andExpect(status().isBadRequest());
        send("10.0.0.3", "a@example.com\\nBcc: b@example.com", "Hello").andExpect(status().isBadRequest());
        send("10.0.0.3", "asha@example.com", " ").andExpect(status().isBadRequest());
        send("10.0.0.3", "asha@example.com", "x".repeat(2001)).andExpect(status().isBadRequest());
        verifyNoInteractions(emailService);
    }

    @Test
    void messagesAreLimited() throws Exception {
        when(emailService.sendContactMessage(any(), any(), any())).thenReturn(true);
        for (int i = 0; i < 5; i++) send("10.0.0.4", "asha@example.com", "Hello").andExpect(status().isNoContent());
        send("10.0.0.4", "asha@example.com", "Hello").andExpect(status().isTooManyRequests());
    }

    @Test
    void helpPagesOpenDirectly() throws Exception {
        for (String page : new String[]{"/help/returns", "/help/contact"})
            mvc.perform(get(page)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
    }
}
