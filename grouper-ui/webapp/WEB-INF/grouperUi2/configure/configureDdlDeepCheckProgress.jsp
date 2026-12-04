<%@ include file="../assetsJsp/commonTaglib.jsp"%>

            <c:choose>
              <c:when test="${grouperRequestContainer.configurationContainer.progressBean.hasException}">
                <%-- the error message is shown at the top of the screen --%>
              </c:when>
              <c:when test="${grouperRequestContainer.configurationContainer.progressBean.complete}">
            <div class="row-fluid">
              <div class="span12">
                <h3>${textContainer.text['configurationDdlDeepCheckResultsLabel'] }</h3>
                <pre style="max-height: 600px; overflow: auto; white-space: pre-wrap; word-wrap: break-word;">${grouperRequestContainer.configurationContainer.ddlCompareResultHtml}</pre>
              </div>
            </div>
              </c:when>
              <c:otherwise>
            <div class="row-fluid">
              <div class="span12">
                <p><i aria-hidden="true" class="fa fa-spinner fa-spin"></i> ${textContainer.text['configurationDdlDeepCheckInProgress'] }</p>
              </div>
            </div>
              </c:otherwise>
            </c:choose>
