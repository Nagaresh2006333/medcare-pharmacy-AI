package com.example.medcare.config;

import com.example.medcare.entity.Address;
import com.example.medcare.entity.Medicine;
import com.example.medcare.entity.Pharmacy;
import com.example.medcare.entity.Role;
import com.example.medcare.entity.User;
import com.example.medcare.repository.AddressRepository;
import com.example.medcare.repository.MedicineRepository;
import com.example.medcare.repository.PharmacyRepository;
import com.example.medcare.repository.UserRepository;
import com.example.medcare.service.IngredientOverlapService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "medcare.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final MedicineRepository medicineRepository;
    private final PharmacyRepository pharmacyRepository;
    private final PasswordEncoder passwordEncoder;
    private final IngredientOverlapService ingredientOverlapService;

    @Override
    public void run(String... args) {
        seedUsers();
        List<Pharmacy> demoPharmacies = seedPharmacies();
        seedMedicines(demoPharmacies);
    }

    private List<Pharmacy> seedPharmacies() {
        Pharmacy apollo = pharmacyRepository.findByLicenseNumberIgnoreCase("DL-KA-BLR-1001").orElseGet(() ->
                pharmacyRepository.save(Pharmacy.builder()
                        .name("Apollo Care Pharmacy")
                        .licenseNumber("DL-KA-BLR-1001")
                        .phone("9800112233")
                        .address("18 CMH Road, Indiranagar")
                        .city("Bengaluru")
                        .state("Karnataka")
                        .pincode("560038")
                        .approved(true)
                        .active(true)
                        .build()));

        Pharmacy wellness = pharmacyRepository.findByLicenseNumberIgnoreCase("DL-KA-BLR-1002").orElseGet(() ->
                pharmacyRepository.save(Pharmacy.builder()
                        .name("Wellness Plus Pharmacy")
                        .licenseNumber("DL-KA-BLR-1002")
                        .phone("9800445566")
                        .address("74 100 Feet Road, Koramangala")
                        .city("Bengaluru")
                        .state("Karnataka")
                        .pincode("560034")
                        .approved(true)
                        .active(true)
                        .build()));

        if (!userRepository.existsByEmailIgnoreCase("pharma1@medcare.local")) {
            userRepository.save(User.builder()
                    .name("Dr. Vikram Rao")
                    .email("pharma1@medcare.local")
                    .password(passwordEncoder.encode("Pharma@123"))
                    .role(Role.ROLE_PHARMACIST)
                    .pharmacy(apollo)
                    .build());
            log.info("Seeded demo pharmacist user: pharma1@medcare.local (Apollo Care Pharmacy)");
        }

        if (!userRepository.existsByEmailIgnoreCase("pharma2@medcare.local")) {
            userRepository.save(User.builder()
                    .name("Dr. Meera Nair")
                    .email("pharma2@medcare.local")
                    .password(passwordEncoder.encode("Pharma@123"))
                    .role(Role.ROLE_PHARMACIST)
                    .pharmacy(wellness)
                    .build());
            log.info("Seeded demo pharmacist user: pharma2@medcare.local (Wellness Plus Pharmacy)");
        }

        return List.of(apollo, wellness);
    }

    private void seedUsers() {
        if (!userRepository.existsByEmailIgnoreCase("admin@medcare.local")) {
            userRepository.save(User.builder()
                    .name("Dr. Priya Sharma")
                    .email("admin@medcare.local")
                    .password(passwordEncoder.encode("Admin@123"))
                    .role(Role.ROLE_ADMIN)
                    .build());
            log.info("Seeded default admin user: admin@medcare.local");
        }

        User customer = userRepository.findByEmailIgnoreCase("user@medcare.local").orElseGet(() -> {
            User saved = userRepository.save(User.builder()
                    .name("Aarav Patel")
                    .email("user@medcare.local")
                    .password(passwordEncoder.encode("User@1234"))
                    .role(Role.ROLE_USER)
                    .build());
            log.info("Seeded default customer user: user@medcare.local");
            return saved;
        });

        if (addressRepository.countByUserId(customer.getId()) == 0) {
            addressRepository.save(Address.builder()
                    .user(customer)
                    .fullName("Aarav Patel")
                    .phone("9876543210")
                    .street("42 MG Road, Indiranagar")
                    .city("Bengaluru")
                    .state("Karnataka")
                    .pincode("560038")
                    .build());
        }
    }

    private void seedMedicines(List<Pharmacy> pharmacies) {
        if (medicineRepository.count() > 0) {
            backfillMissingImages(pharmacies);
            return;
        }

        LocalDate today = LocalDate.now();
        List<Medicine> meds = List.of(
                // Pain & Fever (same-salt Paracetamol pair: Dolo 650 out of stock, Pacimol 650 in stock)
                Medicine.builder()
                        .name("Dolo 650")
                        .activeSalt("Paracetamol 650mg")
                        .manufacturer("Micro Labs")
                        .category("Pain & Fever")
                        .dosageForm("Tablet")
                        .description("Fever reducer and mild-to-moderate analgesic tablet.")
                        .price(new BigDecimal("32.50"))
                        .stockQuantity(0)
                        .rxRequired(false)
                        .batchNumber("DL650-2601")
                        .expiryDate(today.plusMonths(14))
                        .build(),
                Medicine.builder()
                        .name("Pacimol 650")
                        .activeSalt("Paracetamol 650mg")
                        .manufacturer("Ipca Laboratories")
                        .category("Pain & Fever")
                        .dosageForm("Tablet")
                        .description("Affordable generic Paracetamol 650mg tablet for fever and pain relief.")
                        .price(new BigDecimal("21.00"))
                        .stockQuantity(85)
                        .rxRequired(false)
                        .batchNumber("PCM650-2604")
                        .expiryDate(today.plusMonths(18))
                        .build(),
                Medicine.builder()
                        .name("Calpol 500")
                        .activeSalt("Paracetamol 500mg")
                        .manufacturer("GSK")
                        .category("Pain & Fever")
                        .dosageForm("Tablet")
                        .description("Gentle fever and headache relief tablet.")
                        .price(new BigDecimal("19.50"))
                        .stockQuantity(120)
                        .rxRequired(false)
                        .batchNumber("CPL500-2602")
                        .expiryDate(today.plusMonths(15))
                        .build(),
                Medicine.builder()
                        .name("Brufen 400")
                        .activeSalt("Ibuprofen 400mg")
                        .manufacturer("Abbott")
                        .category("Pain & Fever")
                        .dosageForm("Tablet")
                        .description("NSAID for inflammation, muscle pain, and dental aches.")
                        .price(new BigDecimal("26.00"))
                        .stockQuantity(42)
                        .rxRequired(false)
                        .batchNumber("BRF400-2603")
                        .expiryDate(today.plusMonths(12))
                        .build(),
                Medicine.builder()
                        .name("Ecosprin 75")
                        .activeSalt("Aspirin 75mg")
                        .manufacturer("USV Ltd")
                        .category("Cardiac Care")
                        .dosageForm("Tablet")
                        .description("Low-dose enteric-coated antiplatelet tablet for cardiac care.")
                        .price(new BigDecimal("14.00"))
                        .stockQuantity(65)
                        .rxRequired(true)
                        .batchNumber("ECO75-2609")
                        .expiryDate(today.plusDays(45)) // Expiring within 60 days
                        .build(),

                // Antibiotics (same-salt Azithromycin pair + Amoxicillin)
                Medicine.builder()
                        .name("Azithral 500")
                        .activeSalt("Azithromycin 500mg")
                        .manufacturer("Alembic Pharma")
                        .category("Antibiotics")
                        .dosageForm("Tablet")
                        .description("Prescription macrolide antibiotic for bacterial infections.")
                        .price(new BigDecimal("128.00"))
                        .stockQuantity(8) // Low stock (<= 10)
                        .rxRequired(true)
                        .batchNumber("AZT500-2601")
                        .expiryDate(today.plusMonths(11))
                        .build(),
                Medicine.builder()
                        .name("Azee 500")
                        .activeSalt("Azithromycin 500mg")
                        .manufacturer("Cipla")
                        .category("Antibiotics")
                        .dosageForm("Tablet")
                        .description("Generic Azithromycin 500mg prescription antibiotic.")
                        .price(new BigDecimal("96.00"))
                        .stockQuantity(34)
                        .rxRequired(true)
                        .batchNumber("AZE500-2605")
                        .expiryDate(today.plusMonths(16))
                        .build(),
                Medicine.builder()
                        .name("Augmentin 625 Duo")
                        .activeSalt("Amoxicillin 500mg + Clavulanic Acid 125mg")
                        .manufacturer("GSK")
                        .category("Antibiotics")
                        .dosageForm("Tablet")
                        .description("Broad-spectrum prescription antibiotic combination.")
                        .price(new BigDecimal("212.00"))
                        .stockQuantity(19)
                        .rxRequired(true)
                        .batchNumber("AUG625-2606")
                        .expiryDate(today.plusMonths(10))
                        .build(),

                // Digestive Care (same-salt Pantoprazole pair)
                Medicine.builder()
                        .name("Pan 40")
                        .activeSalt("Pantoprazole 40mg")
                        .manufacturer("Alkem")
                        .category("Digestive Care")
                        .dosageForm("Tablet")
                        .description("Proton pump inhibitor for acidity and acid reflux relief.")
                        .price(new BigDecimal("155.00"))
                        .stockQuantity(0) // Out of stock brand
                        .rxRequired(false)
                        .batchNumber("PAN40-2601")
                        .expiryDate(today.plusMonths(14))
                        .build(),
                Medicine.builder()
                        .name("Pantocid 40")
                        .activeSalt("Pantoprazole 40mg")
                        .manufacturer("Sun Pharma")
                        .category("Digestive Care")
                        .dosageForm("Tablet")
                        .description("In-stock Pantoprazole 40mg alternative for GERD and gastritis.")
                        .price(new BigDecimal("118.00"))
                        .stockQuantity(55)
                        .rxRequired(false)
                        .batchNumber("PTC40-2603")
                        .expiryDate(today.plusMonths(19))
                        .build(),
                Medicine.builder()
                        .name("Digene Antacid Gel")
                        .activeSalt("Aluminium Hydroxide + Magnesium Hydroxide + Simethicone")
                        .manufacturer("Abbott")
                        .category("Digestive Care")
                        .dosageForm("Syrup")
                        .description("Fast-acting mint antacid liquid for heartburn and gas.")
                        .price(new BigDecimal("168.00"))
                        .stockQuantity(32)
                        .rxRequired(false)
                        .batchNumber("DIG200-2604")
                        .expiryDate(today.plusMonths(20))
                        .build(),

                // Allergy & Cold
                Medicine.builder()
                        .name("Cetzine 10")
                        .activeSalt("Cetirizine 10mg")
                        .manufacturer("Dr. Reddy's")
                        .category("Allergy & Cold")
                        .dosageForm("Tablet")
                        .description("Relief from sneezing, runny nose, and seasonal allergies.")
                        .price(new BigDecimal("24.00"))
                        .stockQuantity(90)
                        .rxRequired(false)
                        .batchNumber("CTZ10-2602")
                        .expiryDate(today.plusMonths(22))
                        .build(),
                Medicine.builder()
                        .name("Okacet 10")
                        .activeSalt("Cetirizine 10mg")
                        .manufacturer("Cipla")
                        .category("Allergy & Cold")
                        .dosageForm("Tablet")
                        .description("Lower-cost generic Cetirizine 10mg antihistamine tablet.")
                        .price(new BigDecimal("16.50"))
                        .stockQuantity(110)
                        .rxRequired(false)
                        .batchNumber("OKC10-2607")
                        .expiryDate(today.plusMonths(21))
                        .build(),

                // Cough
                Medicine.builder()
                        .name("Benadryl Cough Formula")
                        .activeSalt("Diphenhydramine + Ammonium Chloride")
                        .manufacturer("Johnson & Johnson")
                        .category("Cough")
                        .dosageForm("Syrup")
                        .description("Soothing cough syrup for dry and irritated throat.")
                        .price(new BigDecimal("134.00"))
                        .stockQuantity(28)
                        .rxRequired(false)
                        .batchNumber("BND150-2605")
                        .expiryDate(today.plusMonths(17))
                        .build(),
                Medicine.builder()
                        .name("Ascoril LS Syrup")
                        .activeSalt("Ambroxol + Levosalbutamol + Guaifenesin")
                        .manufacturer("Glenmark")
                        .category("Cough")
                        .dosageForm("Syrup")
                        .description("Mucolytic bronchodilator syrup for productive cough.")
                        .price(new BigDecimal("146.00"))
                        .stockQuantity(9) // Low stock
                        .rxRequired(true)
                        .batchNumber("ASC100-2603")
                        .expiryDate(today.plusDays(38)) // Expiring within 60 days
                        .build(),

                // Vitamins
                Medicine.builder()
                        .name("Limcee Vitamin C 500")
                        .activeSalt("Ascorbic Acid 500mg")
                        .manufacturer("Abbott")
                        .category("Vitamins")
                        .dosageForm("Chewable Tablet")
                        .description("Chewable orange-flavor Vitamin C immunity supplement.")
                        .price(new BigDecimal("25.00"))
                        .stockQuantity(140)
                        .rxRequired(false)
                        .batchNumber("LMC500-2608")
                        .expiryDate(today.plusMonths(24))
                        .build(),
                Medicine.builder()
                        .name("Uprise-D3 60K")
                        .activeSalt("Cholecalciferol 60000 IU")
                        .manufacturer("Alkem")
                        .category("Vitamins")
                        .dosageForm("Capsule")
                        .description("Weekly Vitamin D3 softgel capsule for bone and immune health.")
                        .price(new BigDecimal("138.00"))
                        .stockQuantity(6) // Low stock
                        .rxRequired(false)
                        .batchNumber("UPR60-2601")
                        .expiryDate(today.plusMonths(13))
                        .build(),

                // Cardiac Care
                Medicine.builder()
                        .name("Atorva 10")
                        .activeSalt("Atorvastatin 10mg")
                        .manufacturer("Zydus Lifesciences")
                        .category("Cardiac Care")
                        .dosageForm("Tablet")
                        .description("Prescription statin for cholesterol management and heart health.")
                        .price(new BigDecimal("74.00"))
                        .stockQuantity(40)
                        .rxRequired(true)
                        .batchNumber("ATV10-2604")
                        .expiryDate(today.plusMonths(15))
                        .build(),

                // Diabetes Care
                Medicine.builder()
                        .name("Glycomet 500 SR")
                        .activeSalt("Metformin 500mg")
                        .manufacturer("USV Ltd")
                        .category("Diabetes Care")
                        .dosageForm("Tablet")
                        .description("Sustained-release prescription tablet for Type 2 diabetes.")
                        .price(new BigDecimal("44.00"))
                        .stockQuantity(52)
                        .rxRequired(true)
                        .batchNumber("GLY500-2606")
                        .expiryDate(today.plusMonths(18))
                        .build(),

                // First Aid
                Medicine.builder()
                        .name("Betadine Antiseptic Ointment")
                        .activeSalt("Povidone-Iodine 5%")
                        .manufacturer("Win-Medicare")
                        .category("First Aid")
                        .dosageForm("Ointment")
                        .description("Topical antiseptic ointment for minor cuts, scrapes, and burns.")
                        .price(new BigDecimal("112.00"))
                        .stockQuantity(48)
                        .rxRequired(false)
                        .batchNumber("BTD20-2605")
                        .expiryDate(today.plusMonths(22))
                        .build()
        );

        for (int i = 0; i < meds.size(); i++) {
            Medicine m = meds.get(i);
            m.setImageUrl(categoryImageUrl(m.getCategory()));
            populateIngredientAndStrength(m);
            if (!pharmacies.isEmpty()) {
                m.setPharmacy(pharmacies.get(i % pharmacies.size()));
            }
        }
        medicineRepository.saveAll(meds);
        log.info("Seeded {} realistic medicines across {} pharmacies", meds.size(), pharmacies.size());
    }

    private void backfillMissingImages(List<Pharmacy> pharmacies) {
        List<Medicine> all = medicineRepository.findAll();
        boolean changed = false;
        for (int i = 0; i < all.size(); i++) {
            Medicine m = all.get(i);
            if (m.getImageUrl() == null || m.getImageUrl().isBlank()) {
                m.setImageUrl(categoryImageUrl(m.getCategory()));
                changed = true;
            }
            if (m.getIngredient() == null || m.getIngredient().isBlank()
                    || m.getStrength() == null || m.getStrength().isBlank()) {
                populateIngredientAndStrength(m);
                changed = true;
            }
            if (m.getPharmacy() == null && !pharmacies.isEmpty()) {
                m.setPharmacy(pharmacies.get(i % pharmacies.size()));
                changed = true;
            }
        }
        if (changed) {
            medicineRepository.saveAll(all);
            log.info("Backfilled product images, ingredients, strengths, and pharmacies for existing medicines");
        }
    }

    private void populateIngredientAndStrength(Medicine m) {
        if (m.getIngredient() == null || m.getIngredient().isBlank()) {
            List<String> parsed = ingredientOverlapService.parseIngredientsFromText(m.getActiveSalt());
            m.setIngredient(parsed.isEmpty() ? m.getActiveSalt() : String.join(" + ", parsed));
        }
        if (m.getStrength() == null || m.getStrength().isBlank()) {
            String extracted = ingredientOverlapService.extractStrengthFromText(m.getActiveSalt());
            m.setStrength(extracted.isBlank() ? "Standard" : extracted);
        }
    }

    private String categoryImageUrl(String category) {
        if (category == null) {
            return "/uploads/cat-pain-fever.jpg";
        }
        return switch (category) {
            case "Pain & Fever" -> "/uploads/cat-pain-fever.jpg";
            case "Antibiotics" -> "/uploads/cat-antibiotics.jpg";
            case "Digestive Care" -> "/uploads/cat-digestive-care.jpg";
            case "Allergy & Cold" -> "/uploads/cat-allergy-cold.jpg";
            case "Cough" -> "/uploads/cat-cough.jpg";
            case "Vitamins" -> "/uploads/cat-vitamins.jpg";
            case "Cardiac Care" -> "/uploads/cat-cardiac-care.jpg";
            case "Diabetes Care" -> "/uploads/cat-diabetes-care.jpg";
            case "First Aid" -> "/uploads/cat-first-aid.jpg";
            default -> "/uploads/cat-pain-fever.jpg";
        };
    }
}
