package org.bupt.auth.common.response;

import jakarta.servlet.http.HttpServletResponse;
import org.bupt.auth.common.exception.ErrorCode;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/** JSON errors for the security filter chain, which runs before controller advice. */
@Component
public class JsonResponseWriter {
    private final ObjectMapper mapper;

    public JsonResponseWriter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public void write(HttpServletResponse response, ErrorCode code) throws IOException {
        response.setStatus(Integer.parseInt(code.getCode()));
        response.setContentType("application/json;charset=UTF-8");
        mapper.writeValue(response.getWriter(), R.fail(code));
    }
}
