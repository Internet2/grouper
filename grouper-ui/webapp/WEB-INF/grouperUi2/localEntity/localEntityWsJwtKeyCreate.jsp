<%@ include file="../assetsJsp/commonTaglib.jsp"%>

   <form class="form-inline form-small form-filter" id="createLocalEntityWsJwtKeyFormId">
       <input type="hidden" name="subjectId" value="${grouper:escapeHtml(grouperRequestContainer.subjectContainer.guiSubject.subject.id)}" />
       <input type="hidden" name="sourceId" value="${grouper:escapeHtml(grouperRequestContainer.subjectContainer.guiSubject.subject.sourceId)}" />
       <table class="table table-condensed table-striped">
         <tbody>

          <tr>
            <td style="vertical-align: top; white-space: nowrap;"><strong><label for="keyTypeId">${textContainer.text['localEntityWsJwtKeyTypeLabel']}</label></strong></td>
            <td>
              <select name="localEntityWsJwtKeyType" id="keyTypeId">
                <c:forEach items="${grouperRequestContainer.grouperPasswordContainer.keyTypes}" var="keyType">
                  <option value="${keyType}" ${keyType == grouperRequestContainer.grouperPasswordContainer.defaultKeyType ? 'selected="selected"' : '' }
                    >${textContainer.text['localEntityWsJwtKeyType_' += keyType]}</option>
                </c:forEach>
              </select>
              <br />
              <span class="description">${textContainer.text['localEntityWsJwtKeyTypeHint']}</span>
            </td>
          </tr>

				  <tr>
				    <td style="vertical-align: top; white-space: nowrap;"><strong><label for="cidrId">${textContainer.text['localEntityWsJwtAllowedFromCidrsLabel']}</label></strong></td>
				    <td>
				      <input type="text" style="width: 30em"
				         name="localEntityAllowedFromCidrs" id="cidrId" />
				      <br />
				      <span class="description">${textContainer.text['localEntityAllowedFromCidrsHint']}</span>
				    </td>
				  </tr>
				  
				  <tr>
            <td style="vertical-align: top; white-space: nowrap;"><strong><label for="expiratationDateId">${textContainer.text['localEntityWsJwtExpirationDateLabel']}</label></strong></td>
            <td>
              <input type="text" style="width: 30em"
                 name="localEntityExpiresAtDate" id="expiratationDateId" />
              <br />
              <span class="description">${textContainer.text['localEntityExpiresAtDateHint']}</span>
            </td>
          </tr>
           
           <tr>
             <td>
               <input type="hidden" name="mode" value="add">
             </td>
             <td
               style="white-space: nowrap; padding-top: 2em; padding-bottom: 2em;">
               <input type="submit" class="btn btn-primary"
               aria-controls="createLocalEntityWsJwtKeyFormId" id="submitId"
               value="${textContainer.text['localEntityViewWsJwtKeySaveButton'] }"
               onclick="ajax('../app/UiV2LocalEntity.createWsJwtKeySubmit', {formIds: 'createLocalEntityWsJwtKeyFormId'}); return false;">
               &nbsp; <a class="btn btn-cancel" role="button"
               onclick="return guiV2link('operation=UiV2LocalEntity.viewLocalEntityWSJwtKeys&subjectId=${grouper:escapeUrl(grouperRequestContainer.subjectContainer.guiSubject.subject.id)}&sourceId=${grouper:escapeUrl(grouperRequestContainer.subjectContainer.guiSubject.subject.sourceId)}'); return false;"
               >${textContainer.text['localEntityViewWsJwtKeyCancelButton'] }</a>
             </td>
           </tr>

         </tbody>
       </table>
       
     </form>