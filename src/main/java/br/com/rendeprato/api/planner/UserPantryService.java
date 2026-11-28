package br.com.rendeprato.api.planner;

import br.com.rendeprato.api.auth.UserAccount;
import br.com.rendeprato.api.auth.UserProfileService;
import br.com.rendeprato.api.food.FoodItem;
import br.com.rendeprato.api.food.FoodRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gerenciamento da Despensa salva por usuario autenticado.
 */
@Service
public class UserPantryService {

    private final UserPantryItemRepository userPantryItemRepository;
    private final FoodRepository foodRepository;
    private final UserProfileService userProfileService;

    public UserPantryService(
            UserPantryItemRepository userPantryItemRepository,
            FoodRepository foodRepository,
            UserProfileService userProfileService
    ) {
        this.userPantryItemRepository = userPantryItemRepository;
        this.foodRepository = foodRepository;
        this.userProfileService = userProfileService;
    }

    @Transactional(readOnly = true)
    public List<UserPantryItemResponse> listItems(Jwt jwt) {
        UserAccount user = userProfileService.requireActiveUser(jwt);
        return userPantryItemRepository.findActiveByUserIdOrderByFoodNameAsc(user.getId()).stream()
                .map(UserPantryItemResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, Integer> loadSavedPantryMap(Jwt jwt) {
        if (jwt == null) {
            return Map.of();
        }
        UserAccount user = userProfileService.requireActiveUser(jwt);
        return userPantryItemRepository.findActiveEntriesByUserId(user.getId()).stream()
                .collect(Collectors.toUnmodifiableMap(
                        UserPantryEntry::foodId,
                        UserPantryEntry::availableGrams
                ));
    }

    @Transactional
    public List<UserPantryItemResponse> upsertItems(Jwt jwt, UpsertUserPantryRequest request) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);

        List<Long> requestedIds = request.items().stream()
                .map(PantryItemRequest::foodId)
                .toList();
        Map<Long, FoodItem> activeFoodsById = foodRepository.requireDistinctActiveByIds(
                requestedIds,
                "Alimento duplicado no lote da despensa: ");

        Map<Long, UserPantryItem> mergedByFoodId = new HashMap<>();
        for (UserPantryItem existing : userPantryItemRepository.findAllWithFoodByUserId(user.getId())) {
            mergedByFoodId.put(existing.getFood().getId(), existing);
        }

        List<UserPantryItem> toPersist = new ArrayList<>(request.items().size());
        for (PantryItemRequest item : request.items()) {
            UserPantryItem existing = mergedByFoodId.get(item.foodId());
            if (existing != null) {
                existing.updateAvailableGrams(item.availableGrams());
                toPersist.add(existing);
            } else {
                FoodItem food = activeFoodsById.get(item.foodId());
                UserPantryItem created = new UserPantryItem(user, food, item.availableGrams());
                mergedByFoodId.put(item.foodId(), created);
                toPersist.add(created);
            }
        }

        userPantryItemRepository.saveAllAndFlush(toPersist);

        return mergedByFoodId.values().stream()
                .filter(upi -> upi.getFood().isActive())
                .sorted(Comparator.comparing(upi -> upi.getFood().getName()))
                .map(UserPantryItemResponse::from)
                .toList();
    }

    @Transactional
    public void deleteItem(Jwt jwt, Long foodId) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);
        userPantryItemRepository.deleteByUserIdAndFoodId(user.getId(), foodId);
    }

    @Transactional
    public void resetAllItems(Jwt jwt) {
        UserAccount user = userProfileService.requireActiveUserForUpdate(jwt);
        userPantryItemRepository.deleteAllByUserId(user.getId());
    }
}
