<?xml version="1.0" encoding="UTF-8"?>
<!-- RIDE (Representación Impresa del Documento Electrónico) de la factura SRI v2.1.0 en XSL-FO -->
<xsl:stylesheet version="1.0"
    xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
    xmlns:fo="http://www.w3.org/1999/XSL/Format">

  <xsl:param name="estado" select="'SIN AUTORIZACIÓN'"/>
  <xsl:param name="numeroAutorizacion" select="''"/>
  <xsl:param name="fechaAutorizacion" select="''"/>
  <xsl:param name="codigoBarras" select="''"/>
  <xsl:param name="leyenda" select="''"/>

  <xsl:attribute-set name="celda">
    <xsl:attribute name="border">0.5pt solid #555555</xsl:attribute>
    <xsl:attribute name="padding">3pt</xsl:attribute>
  </xsl:attribute-set>
  <xsl:attribute-set name="th" use-attribute-sets="celda">
    <xsl:attribute name="background-color">#E6ECF2</xsl:attribute>
    <xsl:attribute name="font-weight">bold</xsl:attribute>
    <xsl:attribute name="text-align">center</xsl:attribute>
  </xsl:attribute-set>

  <xsl:template match="/factura">
    <xsl:variable name="it" select="infoTributaria"/>
    <xsl:variable name="if" select="infoFactura"/>
    <fo:root>
      <fo:layout-master-set>
        <fo:simple-page-master master-name="A4" page-width="210mm" page-height="297mm" margin="12mm">
          <fo:region-body margin-bottom="10mm"/>
          <fo:region-after extent="8mm"/>
        </fo:simple-page-master>
      </fo:layout-master-set>
      <fo:page-sequence master-reference="A4">
        <fo:static-content flow-name="xsl-region-after">
          <fo:block font-size="7pt" color="#666666" text-align="center">
            Generado por SaaS de Facturación Electrónica CSE6052 · Página <fo:page-number/>
          </fo:block>
        </fo:static-content>
        <fo:flow flow-name="xsl-region-body" font-family="Helvetica" font-size="8.5pt" line-height="11pt">

          <xsl:if test="$leyenda != ''">
            <fo:block text-align="center" font-weight="bold" color="#B00020" border="0.8pt solid #B00020"
                      padding="3pt" space-after="6pt"><xsl:value-of select="$leyenda"/></fo:block>
          </xsl:if>

          <!-- Cabecera: emisor (izquierda) y datos del comprobante (derecha) -->
          <fo:table table-layout="fixed" width="100%" space-after="6pt">
            <fo:table-column column-width="48%"/>
            <fo:table-column column-width="4%"/>
            <fo:table-column column-width="48%"/>
            <fo:table-body>
              <fo:table-row>
                <fo:table-cell xsl:use-attribute-sets="celda" padding="6pt">
                  <fo:block font-size="14pt" font-weight="bold" color="#1F3A5F" space-after="4pt">
                    <xsl:value-of select="$it/nombreComercial"/>
                  </fo:block>
                  <fo:block font-weight="bold"><xsl:value-of select="$it/razonSocial"/></fo:block>
                  <fo:block space-before="4pt"><fo:inline font-weight="bold">Dirección matriz: </fo:inline><xsl:value-of select="$it/dirMatriz"/></fo:block>
                  <fo:block><fo:inline font-weight="bold">Dirección sucursal: </fo:inline><xsl:value-of select="$if/dirEstablecimiento"/></fo:block>
                  <fo:block><fo:inline font-weight="bold">Obligado a llevar contabilidad: </fo:inline><xsl:value-of select="$if/obligadoContabilidad"/></fo:block>
                </fo:table-cell>
                <fo:table-cell><fo:block/></fo:table-cell>
                <fo:table-cell xsl:use-attribute-sets="celda" padding="6pt">
                  <fo:block><fo:inline font-weight="bold">R.U.C.: </fo:inline><xsl:value-of select="$it/ruc"/></fo:block>
                  <fo:block font-size="13pt" font-weight="bold" space-before="3pt">FACTURA</fo:block>
                  <fo:block>No. <xsl:value-of select="concat($it/estab,'-',$it/ptoEmi,'-',$it/secuencial)"/></fo:block>
                  <fo:block space-before="3pt" font-weight="bold">NÚMERO DE AUTORIZACIÓN</fo:block>
                  <fo:block font-size="7.5pt"><xsl:value-of select="$numeroAutorizacion"/></fo:block>
                  <fo:block><fo:inline font-weight="bold">Estado: </fo:inline><xsl:value-of select="$estado"/></fo:block>
                  <fo:block><fo:inline font-weight="bold">Fecha y hora de autorización: </fo:inline><xsl:value-of select="$fechaAutorizacion"/></fo:block>
                  <fo:block><fo:inline font-weight="bold">Ambiente: </fo:inline>
                    <xsl:choose><xsl:when test="$it/ambiente='2'">PRODUCCIÓN</xsl:when><xsl:otherwise>PRUEBAS</xsl:otherwise></xsl:choose></fo:block>
                  <fo:block><fo:inline font-weight="bold">Emisión: </fo:inline>NORMAL</fo:block>
                  <fo:block space-before="3pt" font-weight="bold">CLAVE DE ACCESO</fo:block>
                  <xsl:if test="$codigoBarras != ''">
                    <fo:block><fo:external-graphic src="url('{$codigoBarras}')" content-width="80mm" content-height="11mm" scaling="non-uniform"/></fo:block>
                  </xsl:if>
                  <fo:block font-size="7.5pt"><xsl:value-of select="$it/claveAcceso"/></fo:block>
                </fo:table-cell>
              </fo:table-row>
            </fo:table-body>
          </fo:table>

          <!-- Comprador -->
          <fo:block xsl:use-attribute-sets="celda" space-after="6pt">
            <fo:block><fo:inline font-weight="bold">Razón social / Nombres: </fo:inline><xsl:value-of select="$if/razonSocialComprador"/></fo:block>
            <fo:block><fo:inline font-weight="bold">Identificación: </fo:inline><xsl:value-of select="$if/identificacionComprador"/>
              <fo:inline font-weight="bold">    Fecha de emisión: </fo:inline><xsl:value-of select="$if/fechaEmision"/></fo:block>
            <fo:block><fo:inline font-weight="bold">Dirección: </fo:inline><xsl:value-of select="$if/direccionComprador"/></fo:block>
          </fo:block>

          <!-- Detalle -->
          <fo:table table-layout="fixed" width="100%" space-after="6pt">
            <fo:table-column column-width="13%"/>
            <fo:table-column column-width="10%"/>
            <fo:table-column column-width="41%"/>
            <fo:table-column column-width="12%"/>
            <fo:table-column column-width="10%"/>
            <fo:table-column column-width="14%"/>
            <fo:table-header>
              <fo:table-row>
                <fo:table-cell xsl:use-attribute-sets="th"><fo:block>Cód. principal</fo:block></fo:table-cell>
                <fo:table-cell xsl:use-attribute-sets="th"><fo:block>Cantidad</fo:block></fo:table-cell>
                <fo:table-cell xsl:use-attribute-sets="th"><fo:block>Descripción</fo:block></fo:table-cell>
                <fo:table-cell xsl:use-attribute-sets="th"><fo:block>Precio unitario</fo:block></fo:table-cell>
                <fo:table-cell xsl:use-attribute-sets="th"><fo:block>Descuento</fo:block></fo:table-cell>
                <fo:table-cell xsl:use-attribute-sets="th"><fo:block>Precio total</fo:block></fo:table-cell>
              </fo:table-row>
            </fo:table-header>
            <fo:table-body>
              <xsl:for-each select="detalles/detalle">
                <fo:table-row>
                  <fo:table-cell xsl:use-attribute-sets="celda"><fo:block><xsl:value-of select="codigoPrincipal"/></fo:block></fo:table-cell>
                  <fo:table-cell xsl:use-attribute-sets="celda"><fo:block text-align="right"><xsl:value-of select="cantidad"/></fo:block></fo:table-cell>
                  <fo:table-cell xsl:use-attribute-sets="celda"><fo:block><xsl:value-of select="descripcion"/></fo:block></fo:table-cell>
                  <fo:table-cell xsl:use-attribute-sets="celda"><fo:block text-align="right"><xsl:value-of select="format-number(precioUnitario,'#,##0.00')"/></fo:block></fo:table-cell>
                  <fo:table-cell xsl:use-attribute-sets="celda"><fo:block text-align="right"><xsl:value-of select="format-number(descuento,'#,##0.00')"/></fo:block></fo:table-cell>
                  <fo:table-cell xsl:use-attribute-sets="celda"><fo:block text-align="right"><xsl:value-of select="format-number(precioTotalSinImpuesto,'#,##0.00')"/></fo:block></fo:table-cell>
                </fo:table-row>
              </xsl:for-each>
            </fo:table-body>
          </fo:table>

          <!-- Información adicional + forma de pago (izq.) y totales (der.) -->
          <fo:table table-layout="fixed" width="100%">
            <fo:table-column column-width="55%"/>
            <fo:table-column column-width="3%"/>
            <fo:table-column column-width="28%"/>
            <fo:table-column column-width="14%"/>
            <fo:table-body>
              <fo:table-row>
                <fo:table-cell number-rows-spanned="6">
                  <fo:block xsl:use-attribute-sets="celda" space-after="5pt">
                    <fo:block font-weight="bold" space-after="2pt">Información adicional</fo:block>
                    <xsl:for-each select="infoAdicional/campoAdicional">
                      <fo:block><fo:inline font-weight="bold"><xsl:value-of select="@nombre"/>: </fo:inline><xsl:value-of select="."/></fo:block>
                    </xsl:for-each>
                  </fo:block>
                  <fo:block xsl:use-attribute-sets="celda">
                    <fo:block font-weight="bold" space-after="2pt">Forma de pago</fo:block>
                    <xsl:for-each select="$if/pagos/pago">
                      <fo:block>
                        <xsl:choose>
                          <xsl:when test="formaPago='01'">01 - Sin utilización del sistema financiero</xsl:when>
                          <xsl:when test="formaPago='16'">16 - Tarjeta de débito</xsl:when>
                          <xsl:when test="formaPago='19'">19 - Tarjeta de crédito</xsl:when>
                          <xsl:when test="formaPago='20'">20 - Otros con utilización del sistema financiero</xsl:when>
                          <xsl:otherwise><xsl:value-of select="formaPago"/></xsl:otherwise>
                        </xsl:choose>
                        : USD <xsl:value-of select="format-number(total,'#,##0.00')"/>
                      </fo:block>
                    </xsl:for-each>
                  </fo:block>
                </fo:table-cell>
                <fo:table-cell number-rows-spanned="6"><fo:block/></fo:table-cell>
                <xsl:call-template name="fila-total"><xsl:with-param name="t" select="'SUBTOTAL SIN IMPUESTOS'"/><xsl:with-param name="v" select="$if/totalSinImpuestos"/></xsl:call-template>
              </fo:table-row>
              <fo:table-row>
                <xsl:call-template name="fila-total"><xsl:with-param name="t" select="'SUBTOTAL 0%'"/>
                  <xsl:with-param name="v" select="sum($if/totalConImpuestos/totalImpuesto[codigoPorcentaje='0']/baseImponible)"/></xsl:call-template>
              </fo:table-row>
              <fo:table-row>
                <xsl:call-template name="fila-total"><xsl:with-param name="t" select="'SUBTOTAL GRAVADO IVA'"/>
                  <xsl:with-param name="v" select="sum($if/totalConImpuestos/totalImpuesto[tarifa &gt; 0]/baseImponible)"/></xsl:call-template>
              </fo:table-row>
              <fo:table-row>
                <xsl:call-template name="fila-total"><xsl:with-param name="t" select="'TOTAL DESCUENTO'"/><xsl:with-param name="v" select="$if/totalDescuento"/></xsl:call-template>
              </fo:table-row>
              <fo:table-row>
                <xsl:call-template name="fila-total"><xsl:with-param name="t" select="'IVA'"/>
                  <xsl:with-param name="v" select="sum($if/totalConImpuestos/totalImpuesto/valor)"/></xsl:call-template>
              </fo:table-row>
              <fo:table-row font-weight="bold">
                <xsl:call-template name="fila-total"><xsl:with-param name="t" select="'VALOR TOTAL'"/><xsl:with-param name="v" select="$if/importeTotal"/></xsl:call-template>
              </fo:table-row>
            </fo:table-body>
          </fo:table>
        </fo:flow>
      </fo:page-sequence>
    </fo:root>
  </xsl:template>

  <xsl:template name="fila-total">
    <xsl:param name="t"/><xsl:param name="v"/>
    <fo:table-cell xsl:use-attribute-sets="celda"><fo:block><xsl:value-of select="$t"/></fo:block></fo:table-cell>
    <fo:table-cell xsl:use-attribute-sets="celda"><fo:block text-align="right"><xsl:value-of select="format-number($v,'#,##0.00')"/></fo:block></fo:table-cell>
  </xsl:template>
</xsl:stylesheet>
