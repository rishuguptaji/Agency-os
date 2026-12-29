package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.ClientDoc
import com.example.data.firestore.ConversationDoc
import com.example.data.firestore.ConversationKind
import com.example.data.firestore.ConversationMessageDoc
import com.example.data.firestore.HrFirestoreRepository
import com.example.data.firestore.PortalFirestoreRepository
import com.example.data.firestore.ProjectDoc
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StaffParticipantOption(
    val uid: String,
    val name: String,
    val subtitle: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class MessagesViewModel(
    val currentUserId: String,
    val currentUserRole: String,
    private val currentUserName: String,
    private val portalRepo: PortalFirestoreRepository,
    private val agencyRepo: AgencyFirestoreRepository,
    private val hrRepo: HrFirestoreRepository
) : ViewModel() {

    val isClient: Boolean = currentUserRole == "client"
    val canCreateRoom: Boolean = !isClient

    private val _kindFilter = MutableStateFlow<ConversationKind?>(null)
    val kindFilter: StateFlow<ConversationKind?> = _kindFilter.asStateFlow()

    private val _selectedConversationId = MutableStateFlow<String?>(null)
    val selectedConversationId: StateFlow<String?> = _selectedConversationId.asStateFlow()

    private val _banner = MutableStateFlow<PortalBanner?>(null)
    val banner: StateFlow<PortalBanner?> = _banner.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    val conversations: StateFlow<List<ConversationDoc>> =
        portalRepo.observeConversations(currentUserId, currentUserRole)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredConversations: StateFlow<List<ConversationDoc>> =
        combine(conversations, _kindFilter) { list, filter ->
            val visible = if (isClient) list.filter { it.kind != ConversationKind.INTERNAL.wire } else list
            if (filter == null) visible else visible.filter { it.kind == filter.wire }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unreadThreadCount: StateFlow<Int> =
        conversations.map { list ->
            list.count { currentUserId !in it.readByUids && it.lastMessagePreview.isNotBlank() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val activeConversation: StateFlow<ConversationDoc?> =
        combine(conversations, _selectedConversationId) { list, id ->
            if (id.isNullOrBlank()) null else list.firstOrNull { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val messages: StateFlow<List<ConversationMessageDoc>> =
        _selectedConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else portalRepo.observeMessages(convId, currentUserRole)
                .onEach { list ->
                    if (list.any { currentUserId !in it.readByUids }) {
                        viewModelScope.launch {
                            portalRepo.markMessagesRead(convId, list, currentUserId)
                        }
                    }
                }
                .catch { emit(emptyList()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val clients: StateFlow<List<ClientDoc>> =
        portalRepo.observePortalClients(currentUserId, currentUserRole)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val projects: StateFlow<List<ProjectDoc>> =
        agencyRepo.observeProjects(currentUserId, currentUserRole)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val staffParticipants: StateFlow<List<StaffParticipantOption>> = run {
        if (isClient) {
            MutableStateFlow<List<StaffParticipantOption>>(emptyList()).asStateFlow()
        } else {
            val employeesFlow = hrRepo.observeEmployees(currentUserId, currentUserRole)
                .map { emps ->
                    emps.filter { !it.isArchived && it.userUid.isNotBlank() && it.userUid != currentUserId }
                        .map { emp ->
                            StaffParticipantOption(
                                uid = emp.userUid,
                                name = emp.fullName.ifBlank { emp.email },
                                subtitle = emp.designation.ifBlank { emp.department }
                            )
                        }
                }
                .catch { emit(emptyList()) }
            val usersFlow = if (currentUserRole == "owner" || currentUserRole == "administrator") {
                agencyRepo.observeAllUsers()
                    .map { users ->
                        users.filter { it.status == "active" && it.role != "client" && it.userId.isNotBlank() && it.userId != currentUserId }
                            .map { u ->
                                StaffParticipantOption(
                                    uid = u.userId,
                                    name = u.displayName.ifBlank { u.email },
                                    subtitle = u.role.replace('_', ' ')
                                )
                            }
                    }
                    .catch { emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
            combine(employeesFlow, usersFlow) { emps, users ->
                (emps + users)
                    .distinctBy { it.uid }
                    .sortedBy { it.name.lowercase() }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        }
    }

    fun setFilter(kind: ConversationKind?) {
        _kindFilter.value = if (isClient && kind == ConversationKind.INTERNAL) null else kind
    }

    fun openConversation(conversationId: String) {
        _selectedConversationId.value = conversationId
        _banner.value = null
    }

    fun closeConversation() {
        _selectedConversationId.value = null
    }

    fun clearBanner() {
        _banner.value = null
    }

    fun createConversation(
        kind: ConversationKind,
        title: String,
        project: ProjectDoc?,
        client: ClientDoc?,
        extraParticipantUids: Set<String> = emptySet(),
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSending.value = true
            _banner.value = null
            val participants = mutableListOf(currentUserId)
            participants.addAll(extraParticipantUids.filter { it.isNotBlank() })
            val resolvedClientId: String
            val resolvedClientUid: String
            when (kind) {
                ConversationKind.INTERNAL -> {
                    resolvedClientId = ""
                    resolvedClientUid = ""
                }
                ConversationKind.PROJECT -> {
                    resolvedClientId = project?.clientId.orEmpty()
                    resolvedClientUid = project?.clientUserUid.orEmpty()
                    project?.managerUid?.takeIf { it.isNotBlank() }?.let { participants += it }
                    project?.teamMemberUids?.forEach { if (it.isNotBlank()) participants += it }
                    if (resolvedClientUid.isNotBlank()) participants += resolvedClientUid
                }
                ConversationKind.CLIENT -> {
                    resolvedClientId = client?.id.orEmpty()
                    resolvedClientUid = client?.clientUserUid.orEmpty()
                    client?.accountManagerUid?.takeIf { it.isNotBlank() }?.let { participants += it }
                    if (resolvedClientUid.isNotBlank()) participants += resolvedClientUid
                }
            }
            val res = portalRepo.createConversation(
                kind = kind,
                title = title,
                projectId = project?.id.orEmpty(),
                clientId = resolvedClientId,
                clientUserUid = resolvedClientUid,
                participantUids = participants
            )
            _isSending.value = false
            res.onSuccess { id ->
                _selectedConversationId.value = id
                onCreated(id)
            }.onFailure { err ->
                _banner.value = PortalBanner(
                    messageRes = if (err.localizedMessage.isNullOrBlank()) R.string.msg_room_create_failed else null,
                    rawMessage = err.localizedMessage,
                    isError = true
                )
            }
        }
    }

    fun sendMessage(
        body: String,
        isInternal: Boolean,
        attachmentTitle: String,
        attachmentUrl: String,
        onSent: () -> Unit = {}
    ) {
        val convId = _selectedConversationId.value ?: return
        viewModelScope.launch {
            _isSending.value = true
            _banner.value = null
            val res = portalRepo.sendMessage(
                conversationId = convId,
                senderName = currentUserName.ifBlank { currentUserRole },
                senderRole = currentUserRole,
                body = body,
                isInternal = if (isClient) false else isInternal,
                attachmentTitle = attachmentTitle,
                attachmentUrl = attachmentUrl
            )
            _isSending.value = false
            res.onSuccess {
                onSent()
            }.onFailure { err ->
                _banner.value = PortalBanner(
                    messageRes = if (err.localizedMessage.isNullOrBlank()) R.string.msg_send_failed else null,
                    rawMessage = err.localizedMessage,
                    isError = true
                )
            }
        }
    }
}
