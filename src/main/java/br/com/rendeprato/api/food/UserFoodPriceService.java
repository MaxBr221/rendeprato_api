package br.com.rendeprato.api.food;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.common.BusinessRuleException;
import br.com.rendeprato.api.common.ResourceNotFoundException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gerenciamento dos Precos Personalizados salvos por usuario autenticado.
 */
@Service
public class UserFoodPriceService {

    private final UserFoodPriceRepository userFoodPriceRepository;
    private final FoodRepository foodRepository;
    private final UserProfileService userProfileService;

    public UserFoodPriceService(
            UserFoodPriceRepository userFoodPriceRepository,
            FoodRepository foodRepository,
            UserProfileService userProfileService
    ) {
        this.userFoodPriceRepository = userFoodPriceRepository;
        this.foodRepository = foodRepository;
        this.userProfileService = userProfileService;
    }

    @Transactional(readOnly = true)
    public List<UserFoodPriceResponse> listPrices(Jwt jwt) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        return userFoodPriceRepository.findActiveByUserIdOrderByFoodNameAsc(user.getId()).stream()
                .map(UserFoodPriceResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> loadSavedPriceMap(Jwt jwt) {
        if (jwt == null) {
            return Map.of();
        }
        UserAccount user = userProfileService.requireActiveUser(jwt);
        return userFoodPriceRepository.findActiveEntriesByUserId(user.getId()).stream()
                .collect(Collectors.toUnmodifiableMap(
                        UserFoodPriceEntry::foodId,
                        UserFoodPriceEntry::priceBrl
                ));
    }

    @Transactional
    public List<UserFoodPriceResponse> upsertPrices(Jwt jwt, UpsertUserFoodPricesRequest request) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);

        Set<Long> requestedFoodIds = new HashSet<>();
        for (UserFoodPriceItemRequest item : request.items()) {
            if (!requestedFoodIds.add(item.foodId())) {
                throw new BusinessRuleException(
                        "Alimento duplicado no lote de precos personalizados: " + item.foodId());
            }
        }

        Map<Long, FoodItem> activeFoodsById = foodRepository.findAllById(requestedFoodIds).stream()
                .filter(FoodItem::isActive)
                .collect(Collectors.toMap(FoodItem::getId, Function.identity()));

        for (UserFoodPriceItemRequest item : request.items()) {
            if (!activeFoodsById.containsKey(item.foodId())) {
                throw new ResourceNotFoundException(
                        "Alimento compravel nao encontrado ou inativo: " + item.foodId());
            }
        }

        Map<Long, UserFoodPrice> mergedByFoodId = new HashMap<>();
        for (UserFoodPrice existing : userFoodPriceRepository.findAllWithFoodByUserId(user.getId())) {
            mergedByFoodId.put(existing.getFood().getId(), existing);
        }

        List<UserFoodPrice> toPersist = new ArrayList<>(request.items().size());
        for (UserFoodPriceItemRequest item : request.items()) {
            UserFoodPrice existing = mergedByFoodId.get(item.foodId());
            if (existing != null) {
                existing.updatePrice(item.priceBrl());
                toPersist.add(existing);
            } else {
                FoodItem food = activeFoodsById.get(item.foodId());
                UserFoodPrice created = new UserFoodPrice(user, food, item.priceBrl());
                mergedByFoodId.put(item.foodId(), created);
                toPersist.add(created);
            }
        }

        userFoodPriceRepository.saveAllAndFlush(toPersist);

        return mergedByFoodId.values().stream()
                .filter(ufp -> ufp.getFood().isActive())
                .sorted(Comparator.comparing(ufp -> ufp.getFood().getName()))
                .map(UserFoodPriceResponse::from)
                .toList();
    }

    @Transactional
    public void deletePrice(Jwt jwt, Long foodId) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);
        userFoodPriceRepository.deleteByUserIdAndFoodId(user.getId(), foodId);
    }

    @Transactional
    public void resetAllPrices(Jwt jwt) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);
        userFoodPriceRepository.deleteAllByUserId(user.getId());
    }
}
