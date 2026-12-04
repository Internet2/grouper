<%@ include file="../assetsJsp/commonTaglib.jsp"%>

${grouper:title('configurationDdlDeepCheckPageTitle')}
            <grouper:browserPage jspName="configureDdlDeepCheck" />
            <div class="bread-header-container">
              <ul class="breadcrumb">
                <li><a href="?operation=UiV2Main.indexMain" onclick="return handleGuiV2LinkClick(event, 'operation=UiV2Main.indexMain');">${textContainer.text['myServicesHomeBreadcrumb'] }</a><span class="divider"><i class='fa fa-angle-right'></i></span></li>
                <li><a href="?operation=UiV2Main.miscellaneous" onclick="return handleGuiV2LinkClick(event, 'operation=UiV2Main.miscellaneous');">${textContainer.text['miscellaneousBreadcrumb'] }</a><span class="divider"><i class='fa fa-angle-right'></i></span></li>
                <li><a href="?operation=UiV2Configure.index" onclick="return handleGuiV2LinkClick(event, 'operation=UiV2Configure.index');">${textContainer.text['configurationIndexBreadcrumb'] }</a><span class="divider"><i class='fa fa-angle-right'></i></span></li>
                <li class="active">${textContainer.text['configurationDdlDeepCheckBreadcrumb'] }</li>
              </ul>
              <div class="page-header blue-gradient">
                <h1>${textContainer.text['configurationDdlDeepCheckTitle'] }</h1>
                <p style="margin-top: -1em; margin-bottom: 1em">${textContainer.text['configurationDdlDeepCheckSubtitle']}</p>
              </div>

            </div>
            <div class="row-fluid">
              <div class="span12">
                <div class="form-actions">
                  <button type="button" class="btn btn-primary" onclick="ajax('../app/UiV2Configure.ddlDeepCheckSubmit'); return false;">${textContainer.text['configurationDdlDeepCheckRunButton'] }</button>
                </div>
              </div>
            </div>
            <%-- the check runs in a thread: its progress, then its results, are drawn here (configureDdlDeepCheckProgress.jsp) --%>
            <c:if test="${grouperRequestContainer.configurationContainer.uniqueId != null}">
            <div id="id_${grouperRequestContainer.configurationContainer.uniqueId}">
            </div>
            </c:if>
