package org.example.sclab5.expense.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.example.sclab5.expense.dto.AccountDto;
import org.example.sclab5.expense.dto.CategoryDto;
import org.example.sclab5.expense.dto.CreateAccountRequest;
import org.example.sclab5.expense.dto.CreateCategoryRequest;
import org.example.sclab5.expense.dto.CreateRecordRequest;
import org.example.sclab5.expense.dto.RecordDto;
import org.example.sclab5.expense.entity.AccountEntity;
import org.example.sclab5.expense.entity.CategoryEntity;
import org.example.sclab5.expense.entity.RecordEntity;
import org.example.sclab5.expense.exception.BusinessException;
import org.example.sclab5.expense.exception.ForbiddenException;
import org.example.sclab5.expense.exception.ResourceNotFoundException;
import org.example.sclab5.expense.repository.AccountRepository;
import org.example.sclab5.expense.repository.CategoryRepository;
import org.example.sclab5.expense.repository.RecordRepository;
import org.example.sclab5.expense.security.AuthenticatedUser;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExpenseService {

    private final CategoryRepository categoryRepository;
    private final AccountRepository accountRepository;
    private final RecordRepository recordRepository;

    public ExpenseService(
            CategoryRepository categoryRepository,
            AccountRepository accountRepository,
            RecordRepository recordRepository
    ) {
        this.categoryRepository = categoryRepository;
        this.accountRepository = accountRepository;
        this.recordRepository = recordRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryDto> getCategories(AuthenticatedUser actor) {
        List<CategoryEntity> categories = (actor.isAdmin() || actor.isAuditor())
                ? categoryRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
                : categoryRepository.findVisibleForUser(actor.userId());
        return categories.stream().map(this::toCategoryDto).toList();
    }

    @Transactional
    public CategoryDto createGlobalCategory(CreateCategoryRequest request, AuthenticatedUser actor) {
        if (!actor.isAdmin()) {
            throw new ForbiddenException("Insufficient privileges");
        }
        CategoryEntity saved = categoryRepository.save(
                new CategoryEntity(request.name().trim(), true, null));
        return toCategoryDto(saved);
    }

    @Transactional
    public CategoryDto createPersonalCategory(CreateCategoryRequest request, AuthenticatedUser actor) {
        if (actor.isAuditor()) {
            throw new ForbiddenException("Auditors have read-only access");
        }
        CategoryEntity saved = categoryRepository.save(
                new CategoryEntity(request.name().trim(), false, actor.userId()));
        return toCategoryDto(saved);
    }

    @Transactional
    public void deleteCategory(Long categoryId, AuthenticatedUser actor) {
        if (actor.isAuditor()) {
            throw new ForbiddenException("Auditors have read-only access");
        }
        CategoryEntity category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category with id " + categoryId + " not found"));
        if (category.isGlobal()) {
            if (!actor.isAdmin()) {
                throw new ForbiddenException("Only admin can delete global categories");
            }
        } else if (!actor.isAdmin()
                && (category.getUserId() == null || !category.getUserId().equals(actor.userId()))) {
            throw new ResourceNotFoundException("Category with id " + categoryId + " not found");
        }
        categoryRepository.delete(category);
    }

    @Transactional
    public AccountDto createAccount(CreateAccountRequest request, AuthenticatedUser actor) {
        if (actor.isAuditor()) {
            throw new ForbiddenException("Auditors have read-only access");
        }
        Long targetUserId = request.userId() == null ? actor.userId() : request.userId();
        if (!actor.isAdmin() && !targetUserId.equals(actor.userId())) {
            throw new ForbiddenException("Cannot create account for another user");
        }
        BigDecimal balance = request.balance() == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : request.balance().setScale(2, RoundingMode.HALF_UP);
        return toAccountDto(accountRepository.save(new AccountEntity(targetUserId, balance)));
    }

    @Transactional(readOnly = true)
    public AccountDto getAccountById(Long accountId, AuthenticatedUser actor) {
        AccountEntity account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account with id " + accountId + " not found"));
        if (!actor.isAdmin() && !actor.isAuditor() && !account.getUserId().equals(actor.userId())) {
            throw new ResourceNotFoundException("Account with id " + accountId + " not found");
        }
        return toAccountDto(account);
    }

    @Transactional(readOnly = true)
    public List<AccountDto> getAccounts(Long userId, AuthenticatedUser actor) {
        Long targetUserId = userId;
        if (!actor.isAdmin() && !actor.isAuditor()) {
            if (targetUserId != null && !targetUserId.equals(actor.userId())) {
                throw new ForbiddenException("Cannot view accounts of another user");
            }
            targetUserId = actor.userId();
        }
        List<AccountEntity> accounts = targetUserId == null
                ? accountRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
                : accountRepository.findByUserIdOrderByIdAsc(targetUserId);
        return accounts.stream().map(this::toAccountDto).toList();
    }

    @Transactional
    public AccountDto topUpAccount(Long accountId, BigDecimal amount, AuthenticatedUser actor) {
        if (actor.isAuditor()) {
            throw new ForbiddenException("Auditors have read-only access");
        }
        AccountEntity account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account with id " + accountId + " not found"));
        if (!actor.isAdmin() && !account.getUserId().equals(actor.userId())) {
            throw new ResourceNotFoundException("Account with id " + accountId + " not found");
        }
        account.setBalance(account.getBalance().add(amount.setScale(2, RoundingMode.HALF_UP)));
        return toAccountDto(accountRepository.save(account));
    }

    @Transactional
    public RecordDto createRecord(CreateRecordRequest request, AuthenticatedUser actor) {
        if (actor.isAuditor()) {
            throw new ForbiddenException("Auditors have read-only access");
        }
        Long targetUserId = request.userId() == null ? actor.userId() : request.userId();
        if (!actor.isAdmin() && !targetUserId.equals(actor.userId())) {
            throw new ForbiddenException("Cannot create record for another user");
        }
        CategoryEntity category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category with id " + request.categoryId() + " not found"));
        if (!category.isGlobal()
                && (category.getUserId() == null || !category.getUserId().equals(targetUserId))
                && !actor.isAdmin()) {
            throw new ResourceNotFoundException("Category with id " + request.categoryId() + " not found");
        }
        AccountEntity account = resolveAccount(targetUserId, request.accountId());
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        if (account.getBalance().compareTo(amount) < 0) {
            throw new BusinessException("insufficient_funds", "Insufficient account balance");
        }
        account.setBalance(account.getBalance().subtract(amount));
        accountRepository.save(account);
        RecordEntity saved = recordRepository.save(new RecordEntity(
                targetUserId,
                category,
                account,
                amount,
                Instant.now().truncatedTo(ChronoUnit.SECONDS)
        ));
        return new RecordDto(
                saved.getId(),
                targetUserId,
                category.getId(),
                account.getId(),
                saved.getCreatedAt(),
                saved.getAmount(),
                account.getBalance()
        );
    }

    @Transactional(readOnly = true)
    public RecordDto getRecordById(Long recordId, AuthenticatedUser actor) {
        RecordEntity record = recordRepository.findById(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Record with id " + recordId + " not found"));
        if (!actor.isAdmin() && !actor.isAuditor() && !record.getUserId().equals(actor.userId())) {
            throw new ResourceNotFoundException("Record with id " + recordId + " not found");
        }
        return toRecordDto(record);
    }

    @Transactional
    public void deleteRecord(Long recordId, AuthenticatedUser actor) {
        if (actor.isAuditor()) {
            throw new ForbiddenException("Auditors have read-only access");
        }
        RecordEntity record = recordRepository.findById(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Record with id " + recordId + " not found"));
        if (!actor.isAdmin() && !record.getUserId().equals(actor.userId())) {
            throw new ResourceNotFoundException("Record with id " + recordId + " not found");
        }
        recordRepository.delete(record);
    }

    @Transactional(readOnly = true)
    public List<RecordDto> filterRecords(Long userId, Long categoryId, AuthenticatedUser actor) {
        if (userId == null && categoryId == null) {
            throw new BusinessException(
                    "invalid_request",
                    "At least one query parameter ('user_id' or 'category_id') is required for filtration"
            );
        }
        Long effectiveUserId = userId;
        if (!actor.isAdmin() && !actor.isAuditor()) {
            if (userId != null && !userId.equals(actor.userId())) {
                throw new ForbiddenException("Cannot filter records of another user");
            }
            effectiveUserId = actor.userId();
        }
        return recordRepository.filterRecords(effectiveUserId, categoryId).stream()
                .map(this::toRecordDto)
                .toList();
    }

    private AccountEntity resolveAccount(Long userId, Long requestedAccountId) {
        if (requestedAccountId != null) {
            AccountEntity account = accountRepository.findByIdForUpdate(requestedAccountId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Account with id " + requestedAccountId + " not found"));
            if (!account.getUserId().equals(userId)) {
                throw new BusinessException("invalid_request", "Account does not belong to the user");
            }
            return account;
        }
        List<AccountEntity> accounts = accountRepository.findByUserIdForUpdate(userId);
        if (accounts.isEmpty()) {
            throw new BusinessException("insufficient_funds", "Insufficient account balance");
        }
        return accounts.get(0);
    }

    private CategoryDto toCategoryDto(CategoryEntity entity) {
        return new CategoryDto(entity.getId(), entity.getName(), entity.isGlobal(), entity.getUserId());
    }

    private AccountDto toAccountDto(AccountEntity entity) {
        return new AccountDto(entity.getId(), entity.getUserId(), entity.getBalance());
    }

    private RecordDto toRecordDto(RecordEntity entity) {
        return new RecordDto(
                entity.getId(),
                entity.getUserId(),
                entity.getCategory().getId(),
                entity.getAccount().getId(),
                entity.getCreatedAt(),
                entity.getAmount(),
                null
        );
    }
}
