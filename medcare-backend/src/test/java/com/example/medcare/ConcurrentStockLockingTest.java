package com.example.medcare;

import com.example.medcare.dto.CartDtos;
import com.example.medcare.dto.OrderDtos;
import com.example.medcare.entity.*;
import com.example.medcare.exception.BadRequestException;
import com.example.medcare.repository.*;
import com.example.medcare.service.CartService;
import com.example.medcare.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real multi-threaded concurrency tests (NO class-level @Transactional so each thread
 * commits its own DB transaction and genuinely contends on PESSIMISTIC_WRITE row locks).
 */
@SpringBootTest
@ActiveProfiles("test")
class ConcurrentStockLockingTest {

    @Autowired private UserRepository userRepository;
    @Autowired private AddressRepository addressRepository;
    @Autowired private MedicineRepository medicineRepository;
    @Autowired private CartService cartService;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orderRepository;

    @Test
    void twoUsersBuyingLastItemSimultaneously_onlyOneSucceedsAndStockNeverGoesNegative() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        User buyerA = userRepository.save(User.builder()
                .name("Buyer A").email("buyera-" + tag + "@test.local").password("enc").role(Role.ROLE_USER).build());
        User buyerB = userRepository.save(User.builder()
                .name("Buyer B").email("buyerb-" + tag + "@test.local").password("enc").role(Role.ROLE_USER).build());

        Address addrA = addressRepository.save(Address.builder()
                .user(buyerA).fullName("Buyer A").phone("9876543210").street("1 A St")
                .city("Bengaluru").state("Karnataka").pincode("560001").build());
        Address addrB = addressRepository.save(Address.builder()
                .user(buyerB).fullName("Buyer B").phone("9876543211").street("2 B St")
                .city("Bengaluru").state("Karnataka").pincode("560002").build());

        Medicine lastItem = medicineRepository.save(Medicine.builder()
                .name("LastItem-" + tag).activeSalt("RaceSalt 10mg").ingredient("RaceSalt").strength("10mg")
                .dosageForm("Tablet").manufacturer("RaceLab").category("Vitamins")
                .price(new BigDecimal("50.00")).stockQuantity(1).rxRequired(false)
                .batchNumber("RACE-" + tag).expiryDate(LocalDate.now().plusMonths(12)).active(true).build());

        cartService.addItem(buyerA.getId(), new CartDtos.AddToCartRequest(lastItem.getId(), 1));
        cartService.addItem(buyerB.getId(), new CartDtos.AddToCartRequest(lastItem.getId(), 1));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger stockFailures = new AtomicInteger();
        CopyOnWriteArrayList<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Runnable taskA = () -> attemptOrder(buyerA.getId(), addrA.getId(), ready, start, successes, stockFailures, unexpectedErrors);
            Runnable taskB = () -> attemptOrder(buyerB.getId(), addrB.getId(), ready, start, successes, stockFailures, unexpectedErrors);

            Future<?> fA = pool.submit(taskA);
            Future<?> fB = pool.submit(taskB);

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            fA.get(15, TimeUnit.SECONDS);
            fB.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(stockFailures.get()).isEqualTo(1);

        Medicine reloaded = medicineRepository.findById(lastItem.getId()).orElseThrow();
        assertThat(reloaded.getStockQuantity()).isZero();
    }

    @Test
    void simultaneousCancellations_neverDoubleRestock() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        User buyer = userRepository.save(User.builder()
                .name("Cancel Buyer").email("cancel-" + tag + "@test.local").password("enc").role(Role.ROLE_USER).build());
        Address addr = addressRepository.save(Address.builder()
                .user(buyer).fullName("Cancel Buyer").phone("9876543212").street("3 C St")
                .city("Bengaluru").state("Karnataka").pincode("560003").build());

        Medicine med = medicineRepository.save(Medicine.builder()
                .name("CancelRace-" + tag).activeSalt("CancelSalt 10mg").ingredient("CancelSalt").strength("10mg")
                .dosageForm("Tablet").manufacturer("RaceLab").category("Vitamins")
                .price(new BigDecimal("30.00")).stockQuantity(10).rxRequired(false)
                .batchNumber("CNL-" + tag).expiryDate(LocalDate.now().plusMonths(12)).active(true).build());

        cartService.addItem(buyer.getId(), new CartDtos.AddToCartRequest(med.getId(), 3));
        OrderDtos.OrderResponse placed = orderService.placeOrder(
                buyer.getId(), new OrderDtos.PlaceOrderRequest(addr.getId(), null, "COD"));
        assertThat(medicineRepository.findById(med.getId()).orElseThrow().getStockQuantity()).isEqualTo(7);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger alreadyCancelled = new AtomicInteger();
        CopyOnWriteArrayList<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Runnable cancelTask = () -> {
                ready.countDown();
                try {
                    start.await();
                    orderService.cancelOrder(buyer.getId(), placed.id(), false);
                    successes.incrementAndGet();
                } catch (BadRequestException ex) {
                    alreadyCancelled.incrementAndGet();
                } catch (Throwable t) {
                    unexpectedErrors.add(t);
                }
            };

            Future<?> f1 = pool.submit(cancelTask);
            Future<?> f2 = pool.submit(cancelTask);

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            f1.get(15, TimeUnit.SECONDS);
            f2.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(alreadyCancelled.get()).isEqualTo(1);

        // Stock must be restored EXACTLY ONCE (10, never 13)
        assertThat(medicineRepository.findById(med.getId()).orElseThrow().getStockQuantity()).isEqualTo(10);
        assertThat(orderRepository.findById(placed.id()).orElseThrow().isStockRestored()).isTrue();
    }

    private void attemptOrder(
            Long userId,
            Long addressId,
            CountDownLatch ready,
            CountDownLatch start,
            AtomicInteger successes,
            AtomicInteger stockFailures,
            List<Throwable> unexpectedErrors) {
        ready.countDown();
        try {
            start.await();
            orderService.placeOrder(userId, new OrderDtos.PlaceOrderRequest(addressId, null, "COD"));
            successes.incrementAndGet();
        } catch (BadRequestException ex) {
            stockFailures.incrementAndGet();
        } catch (Throwable t) {
            unexpectedErrors.add(t);
        }
    }
}
