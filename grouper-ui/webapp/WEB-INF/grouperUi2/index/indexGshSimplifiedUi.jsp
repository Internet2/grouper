<%@ include file="../assetsJsp/commonTaglib.jsp"%>
<c:set var="lang" value="${grouper:localeLanguage()}" />

<!DOCTYPE html>
<html lang="${lang}">
  <!-- start grouperUi2/index/indexCustomUi.jsp -->
  <head><title>${textContainer.text['guiTitle']}</title>
  <%@ include file="../assetsJsp/commonHead.jsp"%>
  <style>
  .alert {
    margin-bottom: 0px;
  }
  .table-condensed td:first-child {
    padding-left: 20px;
  }
  </style>
  </head>
  <body class="full claro">
    <%-- the main landmark this points at arrives with the ajax loaded top container --%>
    <%@ include file="../assetsJsp/skipLink.jsp"%>
    <grouper:browserPage jspName="ajax" />
    <noscript>
      <h3 style="color: #990000">${textContainer.text['indexNoJavascript'] }</h3>    
    </noscript>
    
    <div class="top-container" id="theTopContainer">
    </div>
    
    <%@ include file="../assetsJsp/commonBottom.jsp"%>
  </body>
  <!-- end index.jsp -->
</html>
