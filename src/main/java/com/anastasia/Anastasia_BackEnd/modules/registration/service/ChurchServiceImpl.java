package com.anastasia.Anastasia_BackEnd.modules.registration.service;

import com.anastasia.Anastasia_BackEnd.common.auditing.AuditEventType;
import com.anastasia.Anastasia_BackEnd.common.auditing.AuditLogService;
import com.anastasia.Anastasia_BackEnd.common.config.TenantContext;
import com.anastasia.Anastasia_BackEnd.common.i18n.LocalizedMessageService;
import com.anastasia.Anastasia_BackEnd.common.security.TenantAccessGuard;
import com.anastasia.Anastasia_BackEnd.modules.registration.mappers.ChurchMapper;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.imageasset.ImageAssetEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.imageasset.ImageAssetType;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchDTO;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchResponse;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.church.PublicChurchResponse;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.ChurchRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantRepository;
import com.anastasia.Anastasia_BackEnd.common.utils.ChurchNumberUtils;
import com.anastasia.Anastasia_BackEnd.common.utils.SecurityUtils;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ChurchServiceImpl implements ChurchService{

    private final ChurchRepository churchRepository;
    private final ChurchMapper churchMapper;
    private final TenantRepository tenantRepository;
    private final SecurityUtils securityUtils;
    private final LocalizedMessageService messageService;
    private final AuditLogService auditLogService;
    private final TenantAccessGuard tenantAccessGuard;

    @Override
    public ChurchEntity convertToEntity(ChurchDTO churchDTO) {
        ChurchEntity entity = churchMapper.churchDTOToEntity(churchDTO);

        if (entity.getTenant() == null && TenantContext.getTenantId() != null) {
            UUID tenantId = TenantContext.getTenantId();
            TenantEntity tenant = tenantRepository.findById(tenantId)
                    .orElseThrow(() -> new IllegalStateException(messageService.get(
                            "tenant.notFound.forContext",
                            "Tenant not found for context ID"
                    )));
            entity.setTenant(tenant);
        }

        if (entity.getProfilePicture() != null && entity.getTenant() != null) {
            stampProfilePicture(entity, entity.getProfilePicture());
        }

        return entity;
    }

    @Override
    public ChurchDTO convertToDTO(ChurchEntity churchEntity) {
        return churchMapper.churchEntityToDTO(churchEntity);
    }

    @Override
    public ChurchResponse convertToResponse(ChurchEntity churchEntity) {
        ChurchResponse response = churchMapper.churchEntityToResponse(churchEntity);
        response.setChurchProfileComplete(churchEntity.isComplete());
        return response;
    }

    @Override
    public PublicChurchResponse convertToPublicResponse(ChurchEntity churchEntity) {
        return churchMapper.churchEntityToPublicResponse(churchEntity);
    }

//    @Caching(
//            put = {@CachePut(value = "churches",
//                    key = "#churchId")
//            },
//            evict = {
//                    @CacheEvict(value = "churches_all",
//                        keyGenerator = "tenantAwareKeyGenerator",
//                        allEntries = true),
//                    @CacheEvict(value = "churches_all_list",
//                            keyGenerator = "tenantAwareKeyGenerator",
//                            allEntries = true)
//            }
//    )
    @Override
    public ChurchResponse createChurch(ChurchEntity churchEntity) {

        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null) {
            throw new IllegalStateException(messageService.get(
                    "tenant.context.missing",
                    "Tenant ID is not set in the context"
            ));
        }

        TenantEntity tenant = tenantRepository.findById(TenantContext.getTenantId())
                .orElseThrow(() -> new InvalidDataAccessApiUsageException(messageService.get(
                        "tenant.invalid",
                        "No valid tenant found"
                )));

        churchEntity.setTenant(tenant);
        churchEntity.setUsesOurServices(true);
        applyStatusLifecycle(churchEntity, null);

        churchEntity.setChurchNumber(generateUniqueChurchNumber(churchEntity.getChurchName(), 5));
        if (churchEntity.getProfilePicture() != null) {
            stampProfilePicture(churchEntity, churchEntity.getProfilePicture());
        }
        var savedChurch = churchRepository.save(churchEntity);

        // assign the church back to the tenant
        tenant.assignChurch(savedChurch);
        tenantRepository.save(tenant);

        return convertToResponse(savedChurch);
    }

//    @Cacheable(value = "churches_all", keyGenerator = "tenantAwareKeyGenerator")
    @Override
    @Transactional(readOnly = true)
    public Page<ChurchResponse> findAll(Pageable pageable, String query, Boolean usesOurServices) {
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();
        if (normalizedQuery == null) {
            return churchRepository.findAllFiltered(usesOurServices, pageable).map(this::convertToResponse);
        }
        return churchRepository.search(normalizedQuery, usesOurServices, pageable).map(this::convertToResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PublicChurchResponse> findAllPublic(Pageable pageable, String query, Boolean usesOurServices) {
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();
        if (normalizedQuery == null) {
            return churchRepository.findAllPublicFiltered(usesOurServices, pageable).map(this::convertToPublicResponse);
        }
        return churchRepository.searchPublic(normalizedQuery, usesOurServices, pageable).map(this::convertToPublicResponse);
    }

//    @Cacheable(value = "churches", keyGenerator = "tenantAwareKeyGenerator")
    @Override
    public Optional<ChurchEntity> findOne(Long churchId) {
        return churchRepository.findById(churchId)
                .filter(church -> tenantAccessGuard.canView(tenantIdOf(church)));
    }

    @Override
    public Optional<ChurchEntity> findOneByChurchNumber(String churchNumber) {
        return churchRepository.findByChurchNumber(churchNumber);
    }

    @Override
    public Optional<ChurchEntity> findOneByChurchNumberUsingOurServices(String churchNumber) {
        return churchRepository.findByChurchNumberAndUsesOurServicesTrue(churchNumber);
    }

    @Override
    public Optional<ChurchEntity> findOnePublicByChurchNumber(String churchNumber) {
        return churchRepository.findByChurchNumberAndPublicDirectoryEnabledTrue(churchNumber);
    }

    @Override
    public Optional<ChurchEntity> findOnePublicByChurchNumberUsingOurServices(String churchNumber) {
        return churchRepository.findByChurchNumberAndUsesOurServicesTrueAndPublicDirectoryEnabledTrue(churchNumber);
    }

//    @Cacheable(value = "churches_all_list", keyGenerator = "tenantAwareKeyGenerator")
    public List<ChurchEntity> getChurches(){
        return churchRepository.findAll();
    }


    @Override
    public boolean exists(Long churchId) {
        return churchRepository.existsById(churchId);
    }

//    @Caching(
//            evict = {
//                    @CacheEvict( value = "churches_all",
//                            keyGenerator = "tenantAwareKeyGenerator",
//                            allEntries = true),
//                    @CacheEvict(value = "churches_all_list",
//                            keyGenerator = "tenantAwareKeyGenerator",
//                            allEntries = true),
//                    @CacheEvict(value = "churches",
//                            key = "#churchId")
//            }
//    )
    @Override
    public ChurchResponse updateChurch(Long churchId, ChurchEntity churchEntity) {
        ChurchEntity existingChurch = churchRepository.findById(churchId)
                .filter(church -> tenantAccessGuard.canManage(tenantIdOf(church)))
                .orElseThrow(() -> new EntityNotFoundException(messageService.get(
                        "church.notFound",
                        "Church Not Found"
                )));
        boolean previousPublicDirectoryEnabled = existingChurch.isPublicDirectoryEnabled();

        mergeChurch(existingChurch, churchEntity);
        applyStatusLifecycle(existingChurch, churchEntity.getStatus());
        ChurchEntity savedChurch = churchRepository.save(existingChurch);
        if (previousPublicDirectoryEnabled != savedChurch.isPublicDirectoryEnabled()) {
            auditLogService.record(
                    AuditEventType.PUBLIC_DIRECTORY_VISIBILITY_CHANGED,
                    "SUCCESS",
                    currentActorUserId(),
                    null,
                    savedChurch.getTenant() != null ? savedChurch.getTenant().getId() : TenantContext.getTenantId(),
                    "CHURCH",
                    savedChurch.getChurchId() != null ? savedChurch.getChurchId().toString() : null,
                    null,
                    "publicDirectoryEnabled changed from " + previousPublicDirectoryEnabled
                            + " to " + savedChurch.isPublicDirectoryEnabled()
            );
        }
        return convertToResponse(savedChurch);

    }

//    @Caching(
//            evict = {
//                    @CacheEvict(value = "churches",
//                            key = "#churchId"
//                    ),
//                    @CacheEvict(value = "churches_all",
//                            keyGenerator = "tenantAwareKeyGenerator",
//                            allEntries = true
//                    ),
//                    @CacheEvict(value = "churches_all_list",
//                            keyGenerator = "tenantAwareKeyGenerator",
//                            allEntries = true
//                    )
//            }
//    )
    @Override
    public void deleteChurch(Long churchId) {
        // todo -> deletion should be executed after 30 days of request
        churchRepository.deleteById(churchId);
    }

    private UUID tenantIdOf(ChurchEntity church) {
        return church.getTenant() != null ? church.getTenant().getId() : null;
    }

    private String generateUniqueChurchNumber(String churchName, int length) {
        String baseLetter = ChurchNumberUtils.derivePrefix(churchName);

        String churchNumber;

        do {
            churchNumber = securityUtils.generateUniqueIDNumber(length, baseLetter);
        } while (churchRepository.existsByChurchNumber(churchNumber)); // Keep generating if it already exists
        return churchNumber;
    }

    private void mergeChurch(ChurchEntity target, ChurchEntity incoming) {
        target.setPrefix(incoming.getPrefix());
        target.setPrefixLocal(incoming.getPrefixLocal());
        target.setChurchName(incoming.getChurchName());
        target.setChurchNameLocal(incoming.getChurchNameLocal());
        target.setNeighborhood(incoming.getNeighborhood());
        target.setNeighborhoodLocal(incoming.getNeighborhoodLocal());
        target.setDiocese(incoming.getDiocese());
        target.setDioceseLocal(incoming.getDioceseLocal());
        target.setAddress(incoming.getAddress());
        target.setEmail(incoming.getEmail());
        target.setPhone(incoming.getPhone());
        target.setTimezone(defaultTimezone(incoming.getTimezone(), target.getTimezone()));
        target.setLocale(defaultLocale(incoming.getLocale(), target.getLocale()));
        target.setDenomination(incoming.getDenomination());
        target.setDescription(incoming.getDescription());
        target.setDescriptionLocal(incoming.getDescriptionLocal());
        target.setUsesOurServices(resolveUsesOurServices(target, incoming));
        target.setPublicDirectoryEnabled(incoming.isPublicDirectoryEnabled());
        target.setGpsLocation(incoming.getGpsLocation());
        target.setLatitude(incoming.getLatitude());
        target.setLongitude(incoming.getLongitude());
        target.setWebsite(incoming.getWebsite());
        target.setInstagram(incoming.getInstagram());
        target.setYoutube(incoming.getYoutube());
        target.setFacebook(incoming.getFacebook());
        target.setStatus(incoming.getStatus() != null ? incoming.getStatus() : target.getStatus());
        if (incoming.getProfilePicture() != null) {
            target.setProfilePicture(mergeProfilePicture(target.getProfilePicture(), incoming.getProfilePicture()));
        } else {
            target.setProfilePicture(null);
        }

        if (target.getProfilePicture() != null) {
            stampProfilePicture(target, target.getProfilePicture());
        }
    }

    private void applyStatusLifecycle(ChurchEntity church, com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchStatus requestedStatus) {
        var effectiveStatus = requestedStatus != null ? requestedStatus : church.getStatus();
        if (effectiveStatus == null) {
            effectiveStatus = com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchStatus.DRAFT;
        }

        church.setStatus(effectiveStatus);

        if (effectiveStatus == com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchStatus.ACTIVE) {
            if (church.getActivatedAt() == null) {
                church.setActivatedAt(Instant.now());
            }
            church.setDeactivatedAt(null);
            return;
        }

        if (effectiveStatus == com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchStatus.INACTIVE
                || effectiveStatus == com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchStatus.ARCHIVED) {
            if (church.getDeactivatedAt() == null) {
                church.setDeactivatedAt(Instant.now());
            }
        }
    }

    private boolean resolveUsesOurServices(ChurchEntity target, ChurchEntity incoming) {
        if (target.getTenant() != null && target.getTenant().getId() != null) {
            return true;
        }
        return incoming.isUsesOurServices();
    }

    private void stampProfilePicture(ChurchEntity church, com.anastasia.Anastasia_BackEnd.modules.registration.model.imageasset.ImageAssetEntity profilePicture) {
        profilePicture.setImageAssetType(ImageAssetType.CHURCH);
        profilePicture.setOwnerId(church.getTenant().getId());
        profilePicture.setTenantId(church.getTenant().getId());
    }

    private ImageAssetEntity mergeProfilePicture(ImageAssetEntity existing, ImageAssetEntity incoming) {
        if (incoming == null) {
            return null;
        }
        ImageAssetEntity target = existing != null ? existing : incoming;
        target.setImageUrl(incoming.getImageUrl());
        target.setImageSize(incoming.getImageSize());
        target.setStorageProvider(incoming.getStorageProvider());
        target.setObjectKey(incoming.getObjectKey());
        target.setOriginalFilename(incoming.getOriginalFilename());
        target.setVisibility(incoming.getVisibility());
        target.setUploadedAt(incoming.getUploadedAt());
        target.setUploadedByUserId(incoming.getUploadedByUserId());
        target.setChecksum(incoming.getChecksum());
        target.setContentType(incoming.getContentType());
        target.setFileSizeBytes(incoming.getFileSizeBytes());
        target.setWidth(incoming.getWidth());
        target.setHeight(incoming.getHeight());
        target.setDeletedAt(incoming.getDeletedAt());
        return target;
    }

    private UUID currentActorUserId() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof com.anastasia.Anastasia_BackEnd.core.auth.principal.UserPrincipal principal) {
            return principal.getUserUuid();
        }
        return null;
    }

    private String defaultTimezone(String candidate, String fallback) {
        if (StringUtils.hasText(candidate)) {
            return candidate.trim();
        }
        if (StringUtils.hasText(fallback)) {
            return fallback;
        }
        return "UTC";
    }

    private String defaultLocale(String candidate, String fallback) {
        if (StringUtils.hasText(candidate)) {
            return candidate.trim();
        }
        if (StringUtils.hasText(fallback)) {
            return fallback;
        }
        return "en-US";
    }
}
