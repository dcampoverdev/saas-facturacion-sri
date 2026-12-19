package ec.biu.cse6052.saas;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.biu.cse6052.saas.service.ClaveAccesoService;
import ec.biu.cse6052.saas.service.ValidadorFacturaService;
import ec.biu.cse6052.saas.service.XmlFacturaService;
import ec.biu.cse6052.saas.signature.XadesBesSigner;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "sri.simulado=true")
@AutoConfigureMockMvc
class FlujoFacturacionTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired XadesBesSigner signer;

    private String factura() throws Exception {
        return new ClassPathResource("factura-solinfa.json").getContentAsString(StandardCharsets.UTF_8);
    }

    private String token() throws Exception {
        String r = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"cliente-demo\",\"password\":\"123456\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(r).get("accessToken").asText();
    }

    @Test
    void endpointsProtegidosRespondenUnauthorizedEstandarizado() throws Exception {
        mvc.perform(post("/api/v1/facturas").contentType(MediaType.APPLICATION_JSON).content(factura()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("TOKEN_AUSENTE"));
        mvc.perform(get("/api/v1/facturas").header("Authorization", "Bearer x.y.z"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("TOKEN_INVALIDO"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"cliente-demo\",\"password\":\"mala\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
    }

    @Test
    void flujoCompletoGeneraXmlFirmadoValidoYPdf() throws Exception {
        String h = "Bearer " + token();
        String r = mvc.perform(post("/api/v1/facturas").header("Authorization", h)
                        .contentType(MediaType.APPLICATION_JSON).content(factura()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.importeTotal").value(1760.08))
                .andExpect(jsonPath("$.estado").value("AUTORIZADO"))
                .andReturn().getResponse().getContentAsString();
        JsonNode j = mapper.readTree(r);
        String clave = j.get("claveAcceso").asText();
        assertThat(ClaveAccesoService.esValida(clave)).isTrue();

        String xml = mvc.perform(get("/api/v1/facturas/" + clave + "/xml").header("Authorization", h))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(signer.verificar(XmlFacturaService.parse(xml))).isTrue();

        byte[] pdf = mvc.perform(get("/api/v1/facturas/" + clave + "/pdf").header("Authorization", h))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void xmlAlteradoInvalidaLaFirma() throws Exception {
        String h = "Bearer " + token();
        String xml = mvc.perform(post("/api/v1/facturas/firmar").header("Authorization", h)
                        .contentType(MediaType.APPLICATION_JSON).content(factura()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String alterado = xml.replace("<importeTotal>1760.08</importeTotal>", "<importeTotal>1.00</importeTotal>");
        assertThat(signer.verificar(XmlFacturaService.parse(alterado))).isFalse();
    }

    @Test
    void escenariosDevuelvenLosCuatroEstados() throws Exception {
        String h = "Bearer " + token();
        String[][] casos = {{"AUTORIZADO", "AUTORIZADO"}, {"NO_AUTORIZADO", "NO AUTORIZADO"},
                {"DEVUELTA", "DEVUELTA"}, {"EN_PROCESO", "RECIBIDA"}};
        for (String[] c : casos) {
            mvc.perform(post("/api/v1/facturas?escenarioSri=" + c[0]).header("Authorization", h)
                            .contentType(MediaType.APPLICATION_JSON).content(factura()))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value(c[1]));
        }
    }

    @Test
    void emisorDeOtroRucEsRechazado() throws Exception {
        String h = "Bearer " + token();
        mvc.perform(post("/api/v1/facturas").header("Authorization", h).contentType(MediaType.APPLICATION_JSON)
                        .content(factura().replace("\"ruc\": \"1792345678001\"", "\"ruc\": \"0990000000001\"")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("EMISOR_NO_AUTORIZADO"));
    }

    @Test
    void reglasDeNegocio() throws Exception {
        String h = "Bearer " + token();
        String mala = factura().replace("1712345675", "1712345678").replace("1760.08", "100.00");
        mvc.perform(post("/api/v1/facturas/validar").header("Authorization", h)
                        .contentType(MediaType.APPLICATION_JSON).content(mala))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valido").value(false));
        assertThat(ValidadorFacturaService.cedulaValida("1712345675")).isTrue();
        assertThat(ClaveAccesoService.digitoModulo11("101220260117923456780011001002000000457123456781")).isBetween(0, 9);
    }
}
