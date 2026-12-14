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
import com.liferay.document.library.kernel.model.DLFileEntry;
import com.liferay.document.library.kernel.service.DLAppLocalService;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.object.constants.ObjectEntryFolderConstants;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectEntry;
import com.liferay.object.model.ObjectEntryFolder;
import com.liferay.object.service.ObjectDefinitionLocalService;
import com.liferay.object.service.ObjectEntryFolderLocalService;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.background.task.model.BackgroundTask;
import com.liferay.portal.background.task.service.BackgroundTaskLocalService;
import com.liferay.portal.kernel.backgroundtask.constants.BackgroundTaskConstants;
import com.liferay.portal.kernel.exception.ModelListenerException;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.BaseModelListener;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.ModelListener;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.repository.model.FileEntry;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionResponse;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.transaction.Propagation;
import com.liferay.portal.kernel.transaction.TransactionCallbackUtil;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.portal.kernel.util.FileUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.HashMapDictionary;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.TimeZoneUtil;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.io.Serializable;

import java.nio.charset.StandardCharsets;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;
import org.osgi.framework.ServiceRegistration;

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
		_layout = LayoutTestUtil.addTypeContentLayout(
			_groupLocalService.getGroup(TestPropsValues.getGroupId()));
		_pathFriendlyURLPublic =
			StringPool.SLASH + RandomTestUtil.randomString();
	}

	@Test
	public void testProcessAction() throws Exception {
		_depotEntry = _addDepotEntry();

		GroupTestUtil.updateDisplaySettings(
			_depotEntry.getGroupId(),
			Arrays.asList(LocaleUtil.BRAZIL, LocaleUtil.US), LocaleUtil.BRAZIL);

		_backgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		String folderURL = _getFolderURL(_backgroundTask);

		ObjectEntryFolder objectEntryFolder = _fetchLogsObjectEntryFolder(
			_depotEntry);

		String name = _language.get(LocaleUtil.BRAZIL, "cms-migration-logs");

		Map<Locale, String> labelMap = objectEntryFolder.getLabelMap();

		Assert.assertEquals(name, labelMap.get(LocaleUtil.BRAZIL));

		Assert.assertEquals(name, objectEntryFolder.getName());

		Assert.assertEquals(
			_getFilesObjectEntryFolderId(_depotEntry),
			objectEntryFolder.getParentObjectEntryFolderId());

		Assert.assertEquals(
			_getViewFolderURL(objectEntryFolder.getObjectEntryFolderId()),
			folderURL);

		ObjectEntry objectEntry = _fetchLogsObjectEntry(
			_backgroundTask, _depotEntry);

		Assert.assertEquals(
			LocaleUtil.toLanguageId(LocaleUtil.BRAZIL),
			objectEntry.getDefaultLanguageId());
		Assert.assertEquals(
			objectEntryFolder.getObjectEntryFolderId(),
			objectEntry.getObjectEntryFolderId());
		Assert.assertEquals(
			WorkflowConstants.STATUS_APPROVED, objectEntry.getStatus());

		Map<String, Serializable> values = objectEntry.getValues();

		FileEntry fileEntry =
			_dlAppLocalService.getFileEntryByExternalReferenceCode(
				"CMS_MIGRATION_LOG_" + _backgroundTask.getBackgroundTaskId(),
				_depotEntry.getGroupId());

		Assert.assertEquals(fileEntry.getFileEntryId(), values.get("file"));

		Assert.assertEquals(folderURL, _getFolderURL(_backgroundTask));

		ObjectEntry reusedObjectEntry = _fetchLogsObjectEntry(
			_backgroundTask, _depotEntry);

		Assert.assertEquals(
			objectEntry.getObjectEntryId(),
			reusedObjectEntry.getObjectEntryId());

		values = reusedObjectEntry.getValues();

		Assert.assertEquals(fileEntry.getFileEntryId(), values.get("file"));

		_otherBackgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		Assert.assertEquals(folderURL, _getFolderURL(_otherBackgroundTask));

		objectEntry = _fetchLogsObjectEntry(_otherBackgroundTask, _depotEntry);

		Assert.assertEquals(
			objectEntryFolder.getObjectEntryFolderId(),
			objectEntry.getObjectEntryFolderId());
	}

	@Test
	public void testProcessActionCSV() throws Exception {
		_depotEntry = _addDepotEntry();

		GroupTestUtil.updateDisplaySettings(
			_depotEntry.getGroupId(),
			Arrays.asList(LocaleUtil.BRAZIL, LocaleUtil.US), LocaleUtil.BRAZIL);

		_backgroundTask = _addBackgroundTask(
			_company.getCompanyId(), true, _depotEntry.getDepotEntryId(),
			BackgroundTaskConstants.STATUS_COMPLETED_WITH_ERRORS,
			JSONUtil.put(
				"errors",
				JSONUtil.putAll(
					"a,b", "say \"hi\"", "=1+1", "+1", "-1", "@x", "\tx", "\rx",
					"a\rb", "line1\nline2")
			).put(
				"warnings", JSONUtil.put("warning")
			).toString(),
			_TASK_EXECUTOR_CLASS_NAME);

		_getFolderURL(_backgroundTask);

		byte[] bytes = _getCSVBytes(_backgroundTask, _depotEntry);

		Assert.assertArrayEquals(
			new byte[] {(byte)0xEF, (byte)0xBB, (byte)0xBF},
			Arrays.copyOf(bytes, 3));

		String error = _language.get(LocaleUtil.BRAZIL, "error");

		Assert.assertEquals(
			StringBundler.concat(
				_language.get(LocaleUtil.BRAZIL, "type"), ",",
				_language.get(LocaleUtil.BRAZIL, "message"), "\r\n", error,
				",\"a,b\"\r\n", error, ",\"say \"\"hi\"\"\"\r\n", error,
				",'=1+1\r\n", error, ",'+1\r\n", error, ",'-1\r\n", error,
				",'@x\r\n", error, ",'\tx\r\n", error, ",\"'\rx\"\r\n", error,
				",\"a\rb\"\r\n", error, ",\"line1\nline2\"\r\n",
				_language.get(LocaleUtil.BRAZIL, "warning"), ",warning\r\n"),
			new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8));
	}

	@Test
	public void testProcessActionConcurrently() throws Exception {
		_depotEntry = _addDepotEntry();

		_backgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		TestObjectEntryFolderModelListener testObjectEntryFolderModelListener =
			new TestObjectEntryFolderModelListener();

		ServiceRegistration<?> serviceRegistration = _registerModelListener(
			testObjectEntryFolderModelListener);

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"org.hibernate.engine.jdbc.spi.SqlExceptionHelper",
				LoggerTestUtil.ERROR)) {

			String folderURL = _getFolderURL(_backgroundTask);

			List<LogEntry> logEntries = logCapture.getLogEntries();

			Assert.assertFalse(logEntries.isEmpty());

			ObjectEntryFolder objectEntryFolder =
				testObjectEntryFolderModelListener.getObjectEntryFolder();

			Assert.assertEquals(
				_getViewFolderURL(objectEntryFolder.getObjectEntryFolderId()),
				folderURL);

			ObjectEntry objectEntry = _fetchLogsObjectEntry(
				_backgroundTask, _depotEntry);

			Assert.assertEquals(
				objectEntryFolder.getObjectEntryFolderId(),
				objectEntry.getObjectEntryFolderId());
		}
		finally {
			serviceRegistration.unregister();
		}

		_otherBackgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		ObjectEntryFolder objectEntryFolder = _addObjectEntryFolder(
			_depotEntry, RandomTestUtil.randomString());

		TestDLFileEntryModelListener testDLFileEntryModelListener =
			new TestDLFileEntryModelListener(
				objectEntryFolder.getObjectEntryFolderId());

		serviceRegistration = _registerModelListener(
			testDLFileEntryModelListener);

		try {
			Assert.assertEquals(
				_getViewFolderURL(objectEntryFolder.getObjectEntryFolderId()),
				_getFolderURL(_otherBackgroundTask));

			ObjectEntry objectEntry =
				testDLFileEntryModelListener.getObjectEntry();

			ObjectEntry logsObjectEntry = _fetchLogsObjectEntry(
				_otherBackgroundTask, _depotEntry);

			Assert.assertEquals(
				objectEntry.getObjectEntryId(),
				logsObjectEntry.getObjectEntryId());

			FileEntry fileEntry =
				_dlAppLocalService.getFileEntryByExternalReferenceCode(
					"CMS_MIGRATION_LOG_" +
						_otherBackgroundTask.getBackgroundTaskId(),
					_depotEntry.getGroupId());

			Map<String, Serializable> values = logsObjectEntry.getValues();

			Assert.assertEquals(fileEntry.getFileEntryId(), values.get("file"));
		}
		finally {
			serviceRegistration.unregister();
		}
	}

	@Test
	public void testProcessActionFileName() throws Exception {
		_depotEntry = _addDepotEntry();

		_testProcessActionFileName(
			"Migrac\u0327a\u0303o",
			"cms-migration-migra\u00e7\u00e3o-2026-03-04-0206.csv");
		_testProcessActionFileName(
			"\u0939\u093F\u0928\u094D\u0926\u0940 \u0938\u093E\u0907\u091F",
			"cms-migration-\u0939\u093F\u0928\u094D\u0926\u0940-" +
				"\u0938\u093E\u0907\u091F-2026-03-04-0206.csv");
		_testProcessActionFileName(
			"--Site, 2026!--", "cms-migration-site-2026-2026-03-04-0206.csv");
		_testProcessActionFileName("!!!", "cms-migration-2026-03-04-0206.csv");
	}

	@Test
	public void testProcessActionWithDuplicateObjectEntryFolderName()
		throws Exception {

		_depotEntry = _addDepotEntry();

		String name = _language.get(
			_portal.getSiteDefaultLocale(_depotEntry.getGroupId()),
			"cms-migration-logs");

		_addObjectEntryFolder(_depotEntry, name);

		_backgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		_getFolderURL(_backgroundTask);

		ObjectEntryFolder objectEntryFolder = _fetchLogsObjectEntryFolder(
			_depotEntry);

		Assert.assertEquals(
			StringUtil.appendParentheticalSuffix(
				name, _language.get(LocaleUtil.getSiteDefault(), "copy")),
			objectEntryFolder.getName());

		_otherDepotEntry = _addDepotEntry();

		_objectEntryFolderLocalService.moveObjectEntryFolderToTrash(
			TestPropsValues.getUserId(),
			_addObjectEntryFolder(_otherDepotEntry, name),
			ServiceContextTestUtil.getServiceContext(
				_otherDepotEntry.getGroupId()));

		_otherBackgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _otherDepotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		_getFolderURL(_otherBackgroundTask);

		objectEntryFolder = _fetchLogsObjectEntryFolder(_otherDepotEntry);

		Assert.assertEquals(name, objectEntryFolder.getName());
	}

	@Test
	public void testProcessActionWithMovedObjectEntry() throws Exception {
		_depotEntry = _addDepotEntry();

		_backgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		_getFolderURL(_backgroundTask);

		ObjectEntry objectEntry = _fetchLogsObjectEntry(
			_backgroundTask, _depotEntry);

		ObjectEntryFolder objectEntryFolder = _addObjectEntryFolder(
			_depotEntry, RandomTestUtil.randomString());

		_objectEntryLocalService.moveObjectEntry(
			TestPropsValues.getUserId(), objectEntry.getObjectEntryId(),
			objectEntryFolder.getObjectEntryFolderId(), objectEntry.getValues(),
			ServiceContextTestUtil.getServiceContext(_depotEntry.getGroupId()));

		Assert.assertEquals(
			_getViewFolderURL(objectEntryFolder.getObjectEntryFolderId()),
			_getFolderURL(_backgroundTask));

		objectEntry = _fetchLogsObjectEntry(_backgroundTask, _depotEntry);

		Assert.assertEquals(
			objectEntryFolder.getObjectEntryFolderId(),
			objectEntry.getObjectEntryFolderId());
	}

	@Test
	public void testProcessActionWithObjectEntryFolderInTrash()
		throws Exception {

		_depotEntry = _addDepotEntry();

		_backgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		_getFolderURL(_backgroundTask);

		ObjectEntryFolder objectEntryFolder = _fetchLogsObjectEntryFolder(
			_depotEntry);

		ObjectEntry objectEntry = _fetchLogsObjectEntry(
			_backgroundTask, _depotEntry);

		_objectEntryFolderLocalService.moveObjectEntryFolderToTrash(
			TestPropsValues.getUserId(), objectEntryFolder,
			ServiceContextTestUtil.getServiceContext(_depotEntry.getGroupId()));

		_otherBackgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		Assert.assertEquals(
			_getViewFolderURL(objectEntryFolder.getObjectEntryFolderId()),
			_getFolderURL(_otherBackgroundTask));

		objectEntryFolder = _fetchLogsObjectEntryFolder(_depotEntry);

		Assert.assertEquals(
			_getFilesObjectEntryFolderId(_depotEntry),
			objectEntryFolder.getParentObjectEntryFolderId());
		Assert.assertEquals(
			WorkflowConstants.STATUS_APPROVED, objectEntryFolder.getStatus());

		_objectEntryFolderLocalService.moveObjectEntryFolderToTrash(
			TestPropsValues.getUserId(), objectEntryFolder,
			ServiceContextTestUtil.getServiceContext(_depotEntry.getGroupId()));

		_objectEntryFolderLocalService.deleteObjectEntryFolder(
			objectEntryFolder.getObjectEntryFolderId());

		String folderURL = _getFolderURL(_backgroundTask);

		ObjectEntryFolder addedObjectEntryFolder = _fetchLogsObjectEntryFolder(
			_depotEntry);

		Assert.assertNotEquals(
			objectEntryFolder.getObjectEntryFolderId(),
			addedObjectEntryFolder.getObjectEntryFolderId());
		Assert.assertEquals(
			_getViewFolderURL(addedObjectEntryFolder.getObjectEntryFolderId()),
			folderURL);

		ObjectEntry addedObjectEntry = _fetchLogsObjectEntry(
			_backgroundTask, _depotEntry);

		Assert.assertNotEquals(
			objectEntry.getObjectEntryId(),
			addedObjectEntry.getObjectEntryId());
		Assert.assertEquals(
			addedObjectEntryFolder.getObjectEntryFolderId(),
			addedObjectEntry.getObjectEntryFolderId());
	}

	@Test
	public void testProcessActionWithObjectEntryInTrash() throws Exception {
		_depotEntry = _addDepotEntry();

		_backgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		String folderURL = _getFolderURL(_backgroundTask);

		ObjectEntry objectEntry = _fetchLogsObjectEntry(
			_backgroundTask, _depotEntry);

		_objectEntryLocalService.moveObjectEntryToTrash(
			TestPropsValues.getUserId(), objectEntry,
			ServiceContextTestUtil.getServiceContext(_depotEntry.getGroupId()));

		Assert.assertEquals(folderURL, _getFolderURL(_backgroundTask));

		ObjectEntry restoredObjectEntry = _fetchLogsObjectEntry(
			_backgroundTask, _depotEntry);

		Assert.assertEquals(
			objectEntry.getObjectEntryId(),
			restoredObjectEntry.getObjectEntryId());
		Assert.assertFalse(restoredObjectEntry.isInTrash());

		_objectEntryLocalService.moveObjectEntryToTrash(
			TestPropsValues.getUserId(), restoredObjectEntry,
			ServiceContextTestUtil.getServiceContext(_depotEntry.getGroupId()));

		_objectEntryLocalService.deleteObjectEntry(
			restoredObjectEntry.getObjectEntryId());

		Assert.assertEquals(folderURL, _getFolderURL(_backgroundTask));

		ObjectEntry addedObjectEntry = _fetchLogsObjectEntry(
			_backgroundTask, _depotEntry);

		Assert.assertNotEquals(
			objectEntry.getObjectEntryId(),
			addedObjectEntry.getObjectEntryId());
		Assert.assertFalse(addedObjectEntry.isInTrash());

		FileEntry fileEntry =
			_dlAppLocalService.getFileEntryByExternalReferenceCode(
				"CMS_MIGRATION_LOG_" + _backgroundTask.getBackgroundTaskId(),
				_depotEntry.getGroupId());

		Map<String, Serializable> values = objectEntry.getValues();

		Assert.assertNotEquals(values.get("file"), fileEntry.getFileEntryId());

		values = addedObjectEntry.getValues();

		Assert.assertEquals(fileEntry.getFileEntryId(), values.get("file"));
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

	private ObjectEntryFolder _addObjectEntryFolder(
			DepotEntry depotEntry, String name)
		throws Exception {

		return _addObjectEntryFolder(
			depotEntry, RandomTestUtil.randomString(), name);
	}

	private ObjectEntryFolder _addObjectEntryFolder(
			DepotEntry depotEntry, String externalReferenceCode, String name)
		throws Exception {

		return _objectEntryFolderLocalService.addObjectEntryFolder(
			externalReferenceCode, depotEntry.getGroupId(),
			TestPropsValues.getUserId(),
			_getFilesObjectEntryFolderId(depotEntry), StringPool.BLANK,
			HashMapBuilder.put(
				LocaleUtil.getDefault(), name
			).build(),
			name,
			ServiceContextTestUtil.getServiceContext(depotEntry.getGroupId()));
	}

	private ObjectEntry _fetchLogsObjectEntry(
			BackgroundTask backgroundTask, DepotEntry depotEntry)
		throws Exception {

		ObjectDefinition objectDefinition =
			_objectDefinitionLocalService.
				getObjectDefinitionByExternalReferenceCode(
					"L_CMS_BASIC_DOCUMENT", _company.getCompanyId());

		return _objectEntryLocalService.fetchObjectEntry(
			"CMS_MIGRATION_LOG_" + backgroundTask.getBackgroundTaskId(),
			depotEntry.getGroupId(), objectDefinition.getObjectDefinitionId());
	}

	private ObjectEntryFolder _fetchLogsObjectEntryFolder(
		DepotEntry depotEntry) {

		return _objectEntryFolderLocalService.
			fetchObjectEntryFolderByExternalReferenceCode(
				"CMS_MIGRATION_LOGS", depotEntry.getGroupId(),
				_company.getCompanyId());
	}

	private byte[] _getCSVBytes(
			BackgroundTask backgroundTask, DepotEntry depotEntry)
		throws Exception {

		FileEntry fileEntry =
			_dlAppLocalService.getFileEntryByExternalReferenceCode(
				"CMS_MIGRATION_LOG_" + backgroundTask.getBackgroundTaskId(),
				depotEntry.getGroupId());

		return FileUtil.getBytes(fileEntry.getContentStream());
	}

	private long _getFilesObjectEntryFolderId(DepotEntry depotEntry)
		throws Exception {

		ObjectEntryFolder objectEntryFolder =
			_objectEntryFolderLocalService.
				getObjectEntryFolderByExternalReferenceCode(
					ObjectEntryFolderConstants.EXTERNAL_REFERENCE_CODE_FILES,
					depotEntry.getGroupId(), _company.getCompanyId());

		return objectEntryFolder.getObjectEntryFolderId();
	}

	private String _getFolderURL(BackgroundTask backgroundTask)
		throws Exception {

		JSONObject jsonObject = _processAction(
			backgroundTask, PermissionThreadLocal.getPermissionChecker());

		Assert.assertFalse(jsonObject.toString(), jsonObject.has("error"));

		return jsonObject.getString("folderURL");
	}

	private String _getViewFolderURL(long objectEntryFolderId) {
		return StringBundler.concat(
			_pathFriendlyURLPublic, "/cms/e/view-folder/",
			_portal.getClassNameId(ObjectEntryFolder.class), StringPool.SLASH,
			objectEntryFolderId);
	}

	private JSONObject _processAction(
			BackgroundTask backgroundTask, PermissionChecker permissionChecker)
		throws Exception {

		MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
			new MockLiferayPortletActionRequest();

		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setCompany(_company);
		themeDisplay.setLayout(_layout);
		themeDisplay.setLayoutSet(_layout.getLayoutSet());
		themeDisplay.setLocale(LocaleUtil.US);
		themeDisplay.setPathFriendlyURLPublic(_pathFriendlyURLPublic);
		themeDisplay.setPermissionChecker(permissionChecker);
		themeDisplay.setPlid(_layout.getPlid());
		themeDisplay.setRequest(
			mockLiferayPortletActionRequest.getHttpServletRequest());
		themeDisplay.setScopeGroupId(_layout.getGroupId());
		themeDisplay.setSiteGroupId(_layout.getGroupId());
		themeDisplay.setTimeZone(TimeZoneUtil.getTimeZone("America/Sao_Paulo"));
		themeDisplay.setUser(TestPropsValues.getUser());

		mockLiferayPortletActionRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		mockLiferayPortletActionRequest.setParameter(
			"backgroundTaskId",
			String.valueOf(backgroundTask.getBackgroundTaskId()));
		mockLiferayPortletActionRequest.setParameter(
			"workflowAction",
			String.valueOf(WorkflowConstants.ACTION_SAVE_DRAFT));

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

	private ServiceRegistration<?> _registerModelListener(
		ModelListener<?> modelListener) {

		Bundle bundle = FrameworkUtil.getBundle(
			OpenCMSMigrationLogsMVCActionCommandTest.class);

		BundleContext bundleContext = bundle.getBundleContext();

		return bundleContext.registerService(
			ModelListener.class, modelListener, new HashMapDictionary<>());
	}

	private void _testProcessActionFileName(
			String name, String expectedFileName)
		throws Exception {

		BackgroundTask backgroundTask = _addBackgroundTask(
			_company.getCompanyId(), _depotEntry.getDepotEntryId(),
			_TASK_EXECUTOR_CLASS_NAME);

		backgroundTask.setCreateDate(
			Date.from(Instant.parse("2026-03-04T05:06:00Z")));
		backgroundTask.setName(name);

		backgroundTask = _backgroundTaskLocalService.updateBackgroundTask(
			backgroundTask);

		_backgroundTasks.add(backgroundTask);

		_getFolderURL(backgroundTask);

		FileEntry fileEntry =
			_dlAppLocalService.getFileEntryByExternalReferenceCode(
				"CMS_MIGRATION_LOG_" + backgroundTask.getBackgroundTaskId(),
				_depotEntry.getGroupId());

		Assert.assertEquals(expectedFileName, fileEntry.getFileName());

		ObjectEntry objectEntry = _fetchLogsObjectEntry(
			backgroundTask, _depotEntry);

		Assert.assertEquals(
			expectedFileName,
			objectEntry.getTitleValue(
				LocaleUtil.toLanguageId(
					_portal.getSiteDefaultLocale(_depotEntry.getGroupId()))));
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

	private static final TransactionConfig _transactionConfig =
		TransactionConfig.Factory.create(
			Propagation.REQUIRES_NEW, new Class<?>[] {Exception.class});

	@DeleteAfterTestRun
	private BackgroundTask _backgroundTask;

	@Inject
	private BackgroundTaskLocalService _backgroundTaskLocalService;

	@DeleteAfterTestRun
	private final List<BackgroundTask> _backgroundTasks = new ArrayList<>();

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

	@Inject
	private DLAppLocalService _dlAppLocalService;

	@Inject
	private GroupLocalService _groupLocalService;

	@DeleteAfterTestRun
	private BackgroundTask _inProgressBackgroundTask;

	@Inject
	private JSONFactory _jsonFactory;

	@Inject
	private Language _language;

	@DeleteAfterTestRun
	private Layout _layout;

	@Inject(filter = "mvc.command.name=/cms_migration/open_cms_migration_logs")
	private MVCActionCommand _mvcActionCommand;

	@DeleteAfterTestRun
	private BackgroundTask _noLogsBackgroundTask;

	@Inject
	private ObjectDefinitionLocalService _objectDefinitionLocalService;

	@Inject
	private ObjectEntryFolderLocalService _objectEntryFolderLocalService;

	@Inject
	private ObjectEntryLocalService _objectEntryLocalService;

	@DeleteAfterTestRun
	private BackgroundTask _otherBackgroundTask;

	@DeleteAfterTestRun
	private BackgroundTask _otherCompanyBackgroundTask;

	@DeleteAfterTestRun
	private DepotEntry _otherDepotEntry;

	@DeleteAfterTestRun
	private BackgroundTask _otherExecutorBackgroundTask;

	private String _pathFriendlyURLPublic;

	@Inject
	private Portal _portal;

	@DeleteAfterTestRun
	private User _user;

	private class TestDLFileEntryModelListener
		extends BaseModelListener<DLFileEntry> {

		public ObjectEntry getObjectEntry() {
			return _objectEntry;
		}

		@Override
		public void onAfterCreate(DLFileEntry dlFileEntry)
			throws ModelListenerException {

			if (_invoked ||
				(dlFileEntry.getGroupId() != _depotEntry.getGroupId()) ||
				!Objects.equals(
					dlFileEntry.getExternalReferenceCode(),
					"CMS_MIGRATION_LOG_" +
						_otherBackgroundTask.getBackgroundTaskId())) {

				return;
			}

			_invoked = true;

			TransactionCallbackUtil.registerCommitCallback(
				() -> {
					_objectEntry = _addObjectEntry(dlFileEntry);

					return null;
				});
		}

		private TestDLFileEntryModelListener(long objectEntryFolderId) {
			_objectEntryFolderId = objectEntryFolderId;
		}

		private ObjectEntry _addObjectEntry(DLFileEntry dlFileEntry)
			throws Exception {

			ObjectDefinition objectDefinition =
				_objectDefinitionLocalService.
					getObjectDefinitionByExternalReferenceCode(
						"L_CMS_BASIC_DOCUMENT", _company.getCompanyId());
			String languageId = LocaleUtil.toLanguageId(
				LocaleUtil.getDefault());

			return _objectEntryLocalService.addObjectEntry(
				dlFileEntry.getGroupId(), TestPropsValues.getUserId(),
				objectDefinition.getObjectDefinitionId(), _objectEntryFolderId,
				languageId,
				HashMapBuilder.<String, Serializable>put(
					"externalReferenceCode",
					dlFileEntry.getExternalReferenceCode()
				).put(
					"file", dlFileEntry.getFileEntryId()
				).put(
					"title_i18n",
					HashMapBuilder.put(
						languageId, RandomTestUtil.randomString()
					).build()
				).build(),
				ServiceContextTestUtil.getServiceContext(
					dlFileEntry.getGroupId()));
		}

		private boolean _invoked;
		private ObjectEntry _objectEntry;
		private final long _objectEntryFolderId;

	}

	private class TestObjectEntryFolderModelListener
		extends BaseModelListener<ObjectEntryFolder> {

		public ObjectEntryFolder getObjectEntryFolder() {
			return _objectEntryFolder;
		}

		@Override
		public void onBeforeCreate(ObjectEntryFolder objectEntryFolder)
			throws ModelListenerException {

			if (_invoked ||
				(objectEntryFolder.getGroupId() != _depotEntry.getGroupId()) ||
				!Objects.equals(
					objectEntryFolder.getExternalReferenceCode(),
					"CMS_MIGRATION_LOGS")) {

				return;
			}

			_invoked = true;

			try {
				_objectEntryFolder = TransactionInvokerUtil.invoke(
					_transactionConfig,
					() -> _addObjectEntryFolder(
						_depotEntry, "CMS_MIGRATION_LOGS",
						RandomTestUtil.randomString()));
			}
			catch (Throwable throwable) {
				throw new ModelListenerException(throwable);
			}
		}

		private boolean _invoked;
		private ObjectEntryFolder _objectEntryFolder;

	}

}