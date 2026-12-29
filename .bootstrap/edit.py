base=''
def sub(path,*pairs):
    s=open(base+path).read()
    for a,b in pairs:
        assert s.count(a)>=1,(path,a)
        s=s.replace(a,b,1)
    open(base+path,'w').write(s)
D='core/domain/src/main/kotlin/id/nggr/familycontrol/domain/'
T='core/domain/src/test/kotlin/id/nggr/familycontrol/domain/'
A='app/src/main/kotlin/id/nggr/familycontrol/'
sub(D+'Repositories.kt',
('''    data object Failed : Load<Nothing>
''','''    data object Failed : Load<Nothing>

    /** The server ended this phone's access. */
    data object AccessEnded : Load<Nothing>
'''),
('enum class AuditType { DEVICE_PAIRED, POLICY_CHANGED, SHARING_REQUESTED, SHARING_DECLINED }','''enum class AuditType {
    DEVICE_PAIRED,
    DEVICE_UNLINKED,
    POLICY_CHANGED,
    SHARING_REQUESTED,
    SHARING_DECLINED,
}'''),
('''data class AuditEvent(''','''/** Lets one child phone unlink itself while the guardian is present. */
data class UnlinkCode(val deviceId: String, val code: String, val expiresAt: Instant)

data class AuditEvent('''),
('''    suspend fun createInvitation(): Result<Invitation>
''','''    suspend fun createInvitation(): Result<Invitation>

    suspend fun createUnlinkCode(deviceId: String): Result<UnlinkCode>

    /** Ends a phone's access at once, for example after it was lost. */
    suspend fun revokeDevice(deviceId: String): Result<Unit>
'''))
sub(D+'Invitation.kt',
('    data object TooManyAttempts : InvitationCheck\n','''    data object TooManyAttempts : InvitationCheck

    /** The server could not be asked. Says nothing about the code. */
    data object Unavailable : InvitationCheck
'''),
(''' * This is the reference behaviour used by the demo. In Phase 2 the server owns these rules and a
 * client-side result never grants access.''',''' * Used by the demo only. For real families `backend/worker/src/service.js` owns these rules, and a
 * client-side result never grants access.'''))
sub(D+'SecureReset.kt',
('''    /** For a child device, checks the approval code that the guardian generated. */
    suspend fun isAuthorized(session: SessionState.Active, approvalCode: String): Boolean

    /** Ends running sessions and revokes the device credential. Must be safe to repeat. */
    suspend fun revoke(session: SessionState.Active): Result<Unit>
''','''    /**
     * Ends running sessions and the device's access. For a child device the approval code from
     * the guardian is checked in the same step, so a check can never pass without revoking.
     * Must be safe to repeat.
     */
    suspend fun revoke(session: SessionState.Active, approvalCode: String): RevokeResult
'''),
('enum class ResetResult','enum class RevokeResult { REVOKED, NOT_AUTHORIZED, FAILED }\n\nenum class ResetResult'),
('''        if (!gateway.isAuthorized(session, approvalCode)) return ResetResult.NOT_AUTHORIZED
        if (gateway.revoke(session).isFailure) return ResetResult.REVOKE_FAILED
''','''        when (gateway.revoke(session, approvalCode)) {
            RevokeResult.REVOKED -> Unit
            RevokeResult.NOT_AUTHORIZED -> return ResetResult.NOT_AUTHORIZED
            RevokeResult.FAILED -> return ResetResult.REVOKE_FAILED
        }
'''))
sub(D+'Navigation.kt',('    PARENT_PAIRING(Role.PARENT, false),\n','    PARENT_PAIRING(Role.PARENT, false),\n    PARENT_DEVICES(Role.PARENT, false),\n'))
sub(T+'InvitationAndResetTest.kt',
('''        val authorized: Boolean = true,
        val revokeOk: Boolean = true,
''','''        val revokeResult: RevokeResult = RevokeResult.REVOKED,
'''),
('''        private fun step(name: String, ok: Boolean): Result<Unit> {
            calls += name
            return if (ok) Result.success(Unit) else Result.failure(IllegalStateException(name))
        }

        override suspend fun isAuthorized(session: SessionState.Active, approvalCode: String) =
            authorized

        override suspend fun revoke(session: SessionState.Active) = step("revoke", revokeOk)

        override suspend fun clearRoleData(session: SessionState.Active) = step("clear", clearOk)
''','''        override suspend fun revoke(
            session: SessionState.Active,
            approvalCode: String,
        ): RevokeResult {
            calls += "revoke $approvalCode"
            return revokeResult
        }

        override suspend fun clearRoleData(session: SessionState.Active): Result<Unit> {
            calls += "clear"
            return if (clearOk) Result.success(Unit) else Result.failure(IllegalStateException())
        }
'''),
('listOf("revoke", "clear")','listOf("revoke code", "clear")'),
('FakeGateway(authorized = false) to','FakeGateway(RevokeResult.NOT_AUTHORIZED) to'),
('FakeGateway(revokeOk = false) to','FakeGateway(RevokeResult.FAILED) to'),
('''    fun `unauthorized reset touches nothing`() {
        val gateway = FakeGateway(authorized = false)
        reset(gateway, FakeStore(active))
        assertEquals(emptyList<String>(), gateway.calls)''','''    fun `unauthorized reset clears nothing`() {
        val gateway = FakeGateway(RevokeResult.NOT_AUTHORIZED)
        reset(gateway, FakeStore(active))
        assertEquals(listOf("revoke code"), gateway.calls)'''))
sub(A+'FamilyApp.kt',('provides exactly one `createEnvironment()`. */','provides exactly one `createEnvironment(app)`. */'),
('    val environment: AppEnvironment by lazy { createEnvironment() }\n','''    lateinit var environment: AppEnvironment
        private set

    /** Created here because the real environment has to see the first activity start. */
    override fun onCreate() {
        super.onCreate()
        environment = createEnvironment(this)
    }
'''))
sub(A+'AppViewModel.kt',('            InvitationCheck.TooManyAttempts -> FormStatus(error = R.string.pair_locked)\n','            InvitationCheck.TooManyAttempts -> FormStatus(error = R.string.pair_locked)\n            InvitationCheck.Unavailable -> FormStatus(error = R.string.pair_unavailable)\n'))
sub(A+'Controllers.kt',
('import id.nggr.familycontrol.domain.ParentRepository\n','import id.nggr.familycontrol.domain.ParentRepository\nimport id.nggr.familycontrol.domain.UnlinkCode\n'),
('''    fun createInvitation() {
        scope.launch { _invitation.value = repository.createInvitation().getOrNull() }
    }
''','''    private val _unlinkCode = MutableStateFlow<UnlinkCode?>(null)
    val unlinkCode = _unlinkCode.asStateFlow()

    /** True while a request runs, so a second tap cannot create another code. */
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _requestFailed = MutableStateFlow(false)
    val requestFailed = _requestFailed.asStateFlow()

    fun createInvitation() = request { repository.createInvitation().onSuccess { _invitation.value = it } }

    fun createUnlinkCode(deviceId: String) = request {
        repository.createUnlinkCode(deviceId).onSuccess { _unlinkCode.value = it }
    }

    fun revokeDevice(deviceId: String) = request { repository.revokeDevice(deviceId) }

    fun clearRequestError() {
        _requestFailed.value = false
    }

    private fun request(action: suspend () -> Result<*>) {
        if (!_busy.compareAndSet(expect = false, update = true)) return
        _requestFailed.value = false
        scope.launch {
            _requestFailed.value = action().isFailure
            _busy.value = false
        }
    }
'''))
sub(A+'ui/Components.kt',('''        Load.Failed -> StateMessage(R.string.state_failed_title, R.string.state_failed_body)
''','''        Load.Failed -> StateMessage(R.string.state_failed_title, R.string.state_failed_body)
        Load.AccessEnded -> StateMessage(R.string.state_ended_title, R.string.state_ended_body)
'''))
sub(A+'ui/SharedScreens.kt',('        AuditType.POLICY_CHANGED ->','        AuditType.DEVICE_UNLINKED -> R.string.audit_unlinked\n        AuditType.POLICY_CHANGED ->'))
sub(A+'ui/OnboardingScreens.kt',('R.string.signin_demo','R.string.signin_action'))
sub(A+'ui/ChildScreens.kt',
('ChildHome(overview, controller)\n','ChildHome(overview, controller, form, viewModel)\n'),
('''private fun ChildHome(load: Load<ChildOverview>, controller: ChildController) =
    Page(stringResource(R.string.tab_home)) {
''','''private fun ChildHome(
    load: Load<ChildOverview>,
    controller: ChildController,
    form: FormStatus,
    viewModel: AppViewModel,
) =
    Page(stringResource(R.string.tab_home)) {
'''),
('''            LoadContent(overview.usage) { TodayPanel(it, overview.policy) }
        }
''','''            LoadContent(overview.usage) { TodayPanel(it, overview.policy) }
        }
        if (load is Load.AccessEnded) {
            form.error?.let { ErrorNote(stringResource(it)) }
            // No code is needed: the server confirms that this phone is already unlinked.
            WideButton(stringResource(R.string.pair_again), busy = form.busy) { viewModel.reset("") }
        }
'''))
sub(A+'ui/ParentScreens.kt',
('import androidx.compose.material3.FilledTonalIconButton\n','import androidx.compose.material3.AlertDialog\nimport androidx.compose.material3.FilledTonalIconButton\n'),
('import androidx.compose.material3.MaterialTheme\n','import androidx.compose.material3.MaterialTheme\nimport androidx.compose.material3.OutlinedButton\n'),
('import androidx.compose.material3.Text\n','import androidx.compose.material3.Text\nimport androidx.compose.material3.TextButton\n'),
('import androidx.compose.runtime.Composable\n','import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.LaunchedEffect\n'),
('import id.nggr.familycontrol.domain.DeviceOverview\n','import id.nggr.familycontrol.domain.DeviceOverview\nimport id.nggr.familycontrol.domain.DeviceStatus\n'),
('import java.time.Duration\n','import java.time.Duration\nimport java.time.Instant\n'),
('        Destination.PARENT_PRIVACY -> Page(','        Destination.PARENT_DEVICES -> ParentDevices(controller, viewModel)\n        Destination.PARENT_PRIVACY -> Page('),
('''            LinkRow(stringResource(R.string.privacy_title), {''','''            LinkRow(stringResource(R.string.devices_title), { viewModel.open(Destination.PARENT_DEVICES) })
            LinkRow(stringResource(R.string.privacy_title), {'''))
s=open(base+A+'ui/ParentScreens.kt').read()
i=s.index('@Composable\nprivate fun ParentPairing(')
s=s[:i]+'''/** A one-time code, large enough to read from the other phone. */
@Composable
private fun CodePanel(code: String, expiresAt: Instant, controller: ParentController) =
    Panel(MaterialTheme.colorScheme.primaryContainer) {
        Text(
            code.chunked(3).joinToString(" "),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            stringResource(R.string.code_valid_until, expiresAt.timeLabel(controller.clock)),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }

@Composable
private fun ParentPairing(controller: ParentController, viewModel: AppViewModel) {
    val invitation by controller.invitation.collectAsStateWithLifecycle()
    val busy by controller.busy.collectAsStateWithLifecycle()
    val failed by controller.requestFailed.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { controller.clearRequestError() }
    Page(
        stringResource(R.string.pair_device),
        stringResource(R.string.pair_device_body),
        viewModel::back,
    ) {
        invitation?.let { CodePanel(it.code, it.expiresAt, controller) }
        if (viewModel.demo != null) Note(stringResource(R.string.code_demo_note))
        if (failed) ErrorNote(stringResource(R.string.request_failed))
        WideButton(
            stringResource(R.string.create_code),
            busy = busy,
            onClick = controller::createInvitation,
        )
    }
}

@Composable
private fun ParentDevices(controller: ParentController, viewModel: AppViewModel) {
    val devices by controller.devices.collectAsStateWithLifecycle()
    val unlinkCode by controller.unlinkCode.collectAsStateWithLifecycle()
    val busy by controller.busy.collectAsStateWithLifecycle()
    val failed by controller.requestFailed.collectAsStateWithLifecycle()
    var revoking by remember { mutableStateOf<DeviceStatus?>(null) }
    LaunchedEffect(Unit) { controller.clearRequestError() }
    Page(
        stringResource(R.string.devices_title),
        stringResource(R.string.devices_body),
        viewModel::back,
    ) {
        if (failed) ErrorNote(stringResource(R.string.request_failed))
        LoadContent(devices) { list ->
            for (device in list) key(device.status.id) {
                val status = device.status
                Panel {
                    SectionTitle(status.childName)
                    Note(status.model)
                    unlinkCode?.takeIf { it.deviceId == status.id }
                        ?.let { CodePanel(it.code, it.expiresAt, controller) }
                    OutlinedButton(
                        onClick = { controller.createUnlinkCode(status.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        enabled = !busy,
                    ) { Text(stringResource(R.string.create_unlink_code)) }
                    TextButton(
                        onClick = { revoking = status },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        enabled = !busy,
                    ) {
                        Text(
                            stringResource(R.string.revoke_device),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
    revoking?.let { status ->
        AlertDialog(
            onDismissRequest = { revoking = null },
            title = { Text(stringResource(R.string.revoke_title, status.childName)) },
            text = { Text(stringResource(R.string.revoke_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        revoking = null
                        controller.revokeDevice(status.id)
                    },
                ) {
                    Text(
                        stringResource(R.string.revoke_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { revoking = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
'''
open(base+A+'ui/ParentScreens.kt','w').write(s)
sub('app/src/main/res/values/strings.xml',
('name="signin_demo"','name="signin_action"'),
('    <string name="enroll_failed">','    <string name="pair_unavailable">Kode belum bisa diperiksa. Pastikan HP tersambung ke internet, lalu coba lagi.</string>\n    <string name="enroll_failed">'),
('    <string name="create_code">','''    <string name="devices_title">HP yang terhubung</string>
    <string name="devices_body">Kode persetujuan dipakai saat anak melepas tautan dari HP-nya. Jika HP hilang, cabut aksesnya dari sini.</string>
    <string name="create_unlink_code">Buat kode persetujuan</string>
    <string name="revoke_device">Cabut akses HP ini</string>
    <string name="revoke_title">Cabut akses %1$s?</string>
    <string name="revoke_body">HP ini langsung berhenti berbagi data. Untuk menghubungkannya lagi, buat kode undangan baru.</string>
    <string name="revoke_confirm">Cabut akses</string>
    <string name="request_failed">Permintaan belum berhasil. Periksa koneksi, lalu coba lagi.</string>
    <string name="create_code">'''),
('    <string name="audit_policy">','    <string name="audit_unlinked">Tautan HP dilepas</string>\n    <string name="audit_policy">'),
('    <string name="state_failed_title">','''    <string name="state_ended_title">HP ini sudah tidak terhubung</string>
    <string name="state_ended_body">Aksesnya sudah dicabut, jadi tidak ada data yang dibagikan lagi.</string>
    <string name="pair_again">Mulai dari awal</string>
    <string name="state_failed_title">'''))
B='app/src/demo/kotlin/id/nggr/familycontrol/'
sub(B+'Environment.kt',('fun createEnvironment(): AppEnvironment {','fun createEnvironment(@Suppress("UNUSED_PARAMETER") app: Application): AppEnvironment {'),('package id.nggr.familycontrol\n','package id.nggr.familycontrol\n\nimport android.app.Application\n'))
sub(B+'DemoBackend.kt',
('''    override suspend fun isAuthorized(session: SessionState.Active, approvalCode: String) =
        session.role == Role.PARENT || approvalCode == this.approvalCode

    override suspend fun revoke(session: SessionState.Active): Result<Unit> =
        if (scenario.value == DemoScenario.OFFLINE) offline() else Result.success(Unit)
''','''    override suspend fun revoke(session: SessionState.Active, approvalCode: String) = when {
        scenario.value == DemoScenario.OFFLINE -> RevokeResult.FAILED
        session.role == Role.CHILD && approvalCode != this.approvalCode ->
            RevokeResult.NOT_AUTHORIZED
        else -> RevokeResult.REVOKED
    }
'''),
('import id.nggr.familycontrol.domain.Role\n','import id.nggr.familycontrol.domain.RevokeResult\nimport id.nggr.familycontrol.domain.Role\n'),
('import id.nggr.familycontrol.domain.UsageDay\n','import id.nggr.familycontrol.domain.UnlinkCode\nimport id.nggr.familycontrol.domain.UsageDay\n'),
('''        childSync.value = Fixtures.ago(12)
        issueDemoCodes()
''','''        childSync.value = Fixtures.ago(12)
        revoked.value = emptySet()
        issueDemoCodes()
'''),
('    private val ledger =','    private val revoked = MutableStateFlow(emptySet<String>())\n    private val ledger ='),
('override fun devices(): Flow<Load<List<DeviceOverview>>> = scenario.map { scenario ->','override fun devices() = combine(scenario, revoked) { scenario, revoked ->'),
('''                    Load.PermissionMissing,
                ),
            ).under(scenario)''','''                    Load.PermissionMissing,
                ),
            ).filterNot { it.status.id in revoked }.under(scenario)'''),
('''                ),
            )
        }
    }

    private inner class DemoChild :''','''                ),
            )
        }

        override suspend fun createUnlinkCode(deviceId: String): Result<UnlinkCode> {
            if (scenario.value == DemoScenario.OFFLINE) return offline()
            val expiresAt = clock.instant() + Duration.ofMinutes(10)
            return Result.success(UnlinkCode(deviceId, approvalCode, expiresAt))
        }

        override suspend fun revokeDevice(deviceId: String): Result<Unit> {
            if (scenario.value == DemoScenario.OFFLINE) return offline()
            revoked.update { it + deviceId }
            return Result.success(Unit)
        }
    }

    private inner class DemoChild :'''))
sub('app/src/testDemo/kotlin/id/nggr/familycontrol/DemoAppTest.kt',('''    @Test
    fun enrollmentSurvivesRecreation''','''    @Test
    fun parentCreatesUnlinkCodeAndRevokesPhone() {
        enrollParent()
        tap("Pengaturan")
        tap("HP yang terhubung")
        awaitText("Raka")
        rule.onAllNodes(hasText("Buat kode persetujuan"))[0].performScrollTo().performClick()
        awaitText("246 810")
        screenshot("11-orangtua-hp-terhubung")
        rule.onAllNodes(hasText("Cabut akses HP ini"))[0].performScrollTo().performClick()
        awaitText("Cabut akses Naya?")
        rule.onNode(hasText("Cabut akses") and hasClickAction()).performClick()
        awaitGone("Naya")
        awaitText("Raka")
    }

    @Test
    fun enrollmentSurvivesRecreation'''))
sub('gradle/libs.versions.toml',('robolectric = "4.18.1"\n','robolectric = "4.18.1"\nfirebaseBom = "35.3.0"\ncredentials = "1.6.0"\ngoogleid = "1.2.1"\n'),
('junit = { module','''coroutines-play-services = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-play-services", version.ref = "coroutines" }
firebase-bom = { module = "com.google.firebase:firebase-bom", version.ref = "firebaseBom" }
firebase-auth = { module = "com.google.firebase:firebase-auth" }
firebase-firestore = { module = "com.google.firebase:firebase-firestore" }
credentials = { module = "androidx.credentials:credentials", version.ref = "credentials" }
credentials-play-services = { module = "androidx.credentials:credentials-play-services-auth", version.ref = "credentials" }
googleid = { module = "com.google.android.libraries.identity.googleid:googleid", version.ref = "googleid" }
junit = { module'''))
sub('app/build.gradle.kts',
('        create("prod") { dimension = "environment" }','''        create("prod") {
            dimension = "environment"
            // Public client configuration, not secrets. Empty values give a build that refuses to
            // enroll. See docs/BACKEND_SETUP.md.
            for (name in listOf("API_URL", "FIREBASE_PROJECT_ID", "FIREBASE_APP_ID", "FIREBASE_API_KEY", "GOOGLE_WEB_CLIENT_ID")) {
                val value = providers.gradleProperty("familyGuard.$name").getOrElse("")
                require(value.none { it == '"' || it == '\\\\' }) { "Invalid familyGuard.$name" }
                buildConfigField("String", name, "\\"$value\\"")
            }
        }'''),
('    buildFeatures { compose = true }','''    buildFeatures {
        compose = true
        buildConfig = true
    }'''),
('    testImplementation(platform(libs.compose.bom))','''    // Only the real environment can reach a network. The demo stays without any permission.
    "prodImplementation"(platform(libs.firebase.bom))
    "prodImplementation"(libs.firebase.auth)
    "prodImplementation"(libs.firebase.firestore)
    "prodImplementation"(libs.credentials)
    "prodImplementation"(libs.credentials.play.services)
    "prodImplementation"(libs.googleid)
    "prodImplementation"(libs.coroutines.play.services)

    testImplementation(platform(libs.compose.bom))'''))
sub('app/src/main/AndroidManifest.xml',('<!-- Phase 1 requests no permissions and declares no services. ManifestPrivacyTest enforces it. -->','''<!-- Requests no permissions and declares no services. Libraries of the prod environment add
     network access. DemoAppTest and ProdAppTest enforce both lists. -->'''))
