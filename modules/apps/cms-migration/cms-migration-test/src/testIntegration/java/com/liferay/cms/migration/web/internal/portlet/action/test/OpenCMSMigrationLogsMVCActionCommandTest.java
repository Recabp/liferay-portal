/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.cms.migration.web.internal.portlet.action.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.counter.kernel.service.CounterLocalService;
import com.liferay.depot.constants.DepotConstants;
import com.liferay.depot.model.DepotEntry;
import com.liferay.depot.service.DepotEntryLocalService;
import com.liferay.object.model.ObjectEntryFolder;
import com.liferay.object.service.ObjectEntryFolderLocalService;
import com.liferay.portal.background.task.model.BackgroundTask;
import com.liferay.portal.background.task.service.BackgroundTaskLocalService;
import com.liferay.portal.kernel.backgroundtask.constants.BackgroundTaskConstants;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionResponse;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.TimeZoneUtil;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.io.Serializable;

import java.util.Date;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @author Renato Cesar Pinheiro
 */
@RunWith(Arquillian.class)
public class OpenCMSMigrationLogsMVCActionCommandTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_company = _companyLocalService.getCompany(
			TestPropsValues.getCompanyId());
	}

	@Test
	public void testProcessActionWithUnavailableLogs() throws Exception {
		_depotEntry = _addDepotEntry();

		String statusMessage = JSONUtil.put(
			"errors", JSONUtil.put(RandomTestUtil.randomString())
		).toString();

		BackgroundTask deletedBackgroundTask = _addBackgroundTask(
			_company.getCompanyId(), true, _depotEntry.getDepotEntryId(),
			BackgroundTaskConstants.STATUS_COMPLETED_WITH_ERRORS, statusMessage,
			_TASK_EXECUTOR_CLASS_NAME);

		_backgroundTaskLocalService.deleteBackgroundTask(deletedBackgroundTask);

		_testProcessActionWithUnavailableLogs(
			deletedBackgroundTask, _depotEntry);

		_inProgressBackgroundTask = _addBackgroundTask(
			_company.getCompanyId(), false, _depotEntry.getDepotEntryId(),
			BackgroundTaskConstants.STATUS_IN_PROGRESS, statusMessage,
			_TASK_EXECUTOR_CLASS_NAME);

		_testProcessActionWithUnavailableLogs(
			_inProgressBackgroundTask, _depotEntry);

		_noLogsBackgroundTask = _addBackgroundTask(
			_company.getCompanyId(), true, _depotEntry.getDepotEntryId(),
			BackgroundTaskConstants.STATUS_SUCCESSFUL, null,
			_TASK_EXECUTOR_CLASS_NAME);

		_testProcessActionWithUnavailableLogs(
			_noLogsBackgroundTask, _depotEntry);

		DepotEntry depotEntry = _addDepotEntry();

		_deletedDepotEntryBackgroundTask = _addBackgroundTask(
			_company.getCompanyId(), true, depotEntry.getDepotEntryId(),
			BackgroundTaskConstants.STATUS_COMPLETED_WITH_ERRORS, statusMessage,
			_TASK_EXECUTOR_CLASS_NAME);

		_depotEntryLocalService.deleteDepotEntry(depotEntry);

		_testProcessActionWithUnavailableLogs(
			_deletedDepotEntryBackgroundTask, depotEntry);
	}

	@Test
	public void testProcessActionWithoutPermission() throws Exception {
		_depotEntry = _addDepotEntry();

		_backgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);
		_otherCompanyBackgroundTask = _addBackgroundTask(
			RandomTestUtil.randomLong(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);
		_otherExecutorBackgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			RandomTestUtil.randomString());

		_user = UserTestUtil.addUser();

		_testProcessActionWithoutPermission(
			_backgroundTask, PermissionCheckerFactoryUtil.create(_user));

		_testProcessActionWithoutPermission(
			_otherCompanyBackgroundTask,
			PermissionThreadLocal.getPermissionChecker());
		_testProcessActionWithoutPermission(
			_otherExecutorBackgroundTask,
			PermissionThreadLocal.getPermissionChecker());
	}

	private BackgroundTask _addBackgroundTask(
			long companyId, boolean completed, long depotEntryId, int status,
			String statusMessage, String taskExecutorClassName)
		throws Exception {

		BackgroundTask backgroundTask =
			_backgroundTaskLocalService.createBackgroundTask(
				_counterLocalService.increment());

		backgroundTask.setGroupId(_company.getGroupId());
		backgroundTask.setCompanyId(companyId);
		backgroundTask.setUserId(TestPropsValues.getUserId());
		backgroundTask.setCreateDate(new Date());
		backgroundTask.setName(RandomTestUtil.randomString());
		backgroundTask.setTaskExecutorClassName(taskExecutorClassName);
		backgroundTask.setTaskContextMap(
			HashMapBuilder.<String, Serializable>put(
				"depotEntryId", depotEntryId
			).build());
		backgroundTask.setCompleted(completed);
		backgroundTask.setStatus(status);
		backgroundTask.setStatusMessage(statusMessage);

		return _backgroundTaskLocalService.updateBackgroundTask(backgroundTask);
	}

	private BackgroundTask _addBackgroundTask(
			long companyId, long depotEntryId, String taskExecutorClassName)
		throws Exception {

		return _addBackgroundTask(
			companyId, true, depotEntryId,
			BackgroundTaskConstants.STATUS_COMPLETED_WITH_ERRORS,
			JSONUtil.put(
				"errors", JSONUtil.put(RandomTestUtil.randomString())
			).toString(),
			taskExecutorClassName);
	}

	private DepotEntry _addDepotEntry() throws Exception {
		return _depotEntryLocalService.addDepotEntry(
			HashMapBuilder.put(
				LocaleUtil.getDefault(), RandomTestUtil.randomString()
			).build(),
			HashMapBuilder.put(
				LocaleUtil.getDefault(), RandomTestUtil.randomString()
			).build(),
			DepotConstants.TYPE_SPACE,
			ServiceContextTestUtil.getServiceContext(_company.getGroupId()));
	}

	private ObjectEntryFolder _fetchLogsObjectEntryFolder(
		DepotEntry depotEntry) {

		return _objectEntryFolderLocalService.
			fetchObjectEntryFolderByExternalReferenceCode(
				"CMS_MIGRATION_LOGS", depotEntry.getGroupId(),
				_company.getCompanyId());
	}

	private JSONObject _processAction(
			BackgroundTask backgroundTask, PermissionChecker permissionChecker)
		throws Exception {

		MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
			new MockLiferayPortletActionRequest();

		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setCompany(_company);
		themeDisplay.setLocale(LocaleUtil.US);
		themeDisplay.setPermissionChecker(permissionChecker);
		themeDisplay.setTimeZone(TimeZoneUtil.getDefault());

		mockLiferayPortletActionRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		mockLiferayPortletActionRequest.setParameter(
			"backgroundTaskId",
			String.valueOf(backgroundTask.getBackgroundTaskId()));

		MockLiferayPortletActionResponse mockLiferayPortletActionResponse =
			new MockLiferayPortletActionResponse();

		_mvcActionCommand.processAction(
			mockLiferayPortletActionRequest, mockLiferayPortletActionResponse);

		MockHttpServletResponse mockHttpServletResponse =
			(MockHttpServletResponse)
				mockLiferayPortletActionResponse.getHttpServletResponse();

		return _jsonFactory.createJSONObject(
			mockHttpServletResponse.getContentAsString());
	}

	private void _testProcessActionWithUnavailableLogs(
			BackgroundTask backgroundTask, DepotEntry depotEntry)
		throws Exception {

		JSONObject jsonObject = _processAction(
			backgroundTask, PermissionThreadLocal.getPermissionChecker());

		Assert.assertEquals(
			_language.get(LocaleUtil.US, "cms-migration-logs-not-available"),
			jsonObject.getString("error"));
		Assert.assertFalse(jsonObject.has("folderURL"));

		Assert.assertNull(_fetchLogsObjectEntryFolder(depotEntry));
	}

	private void _testProcessActionWithoutPermission(
			BackgroundTask backgroundTask, PermissionChecker permissionChecker)
		throws Exception {

		JSONObject jsonObject = _processAction(
			backgroundTask, permissionChecker);

		Assert.assertEquals(
			_language.get(
				LocaleUtil.US,
				"you-do-not-have-permission-to-access-the-requested-resource"),
			jsonObject.getString("error"));
		Assert.assertFalse(jsonObject.has("folderURL"));

		Assert.assertNull(_fetchLogsObjectEntryFolder(_depotEntry));
	}

	private static final String _TASK_EXECUTOR_CLASS_NAME =
		"com.liferay.cms.migration.web.internal.background.task." +
			"CMSMigrationBackgroundTaskExecutor";

	@DeleteAfterTestRun
	private BackgroundTask _backgroundTask;

	@Inject
	private BackgroundTaskLocalService _backgroundTaskLocalService;

	private Company _company;

	@Inject
	private CompanyLocalService _companyLocalService;

	@Inject
	private CounterLocalService _counterLocalService;

	@DeleteAfterTestRun
	private BackgroundTask _deletedDepotEntryBackgroundTask;

	@DeleteAfterTestRun
	private DepotEntry _depotEntry;

	@Inject
	private DepotEntryLocalService _depotEntryLocalService;

	@DeleteAfterTestRun
	private BackgroundTask _inProgressBackgroundTask;

	@Inject
	private JSONFactory _jsonFactory;

	@Inject
	private Language _language;

	@Inject(filter = "mvc.command.name=/cms_migration/open_cms_migration_logs")
	private MVCActionCommand _mvcActionCommand;

	@DeleteAfterTestRun
	private BackgroundTask _noLogsBackgroundTask;

	@Inject
	private ObjectEntryFolderLocalService _objectEntryFolderLocalService;

	@DeleteAfterTestRun
	private BackgroundTask _otherCompanyBackgroundTask;

	@DeleteAfterTestRun
	private BackgroundTask _otherExecutorBackgroundTask;

	@DeleteAfterTestRun
	private User _user;

}