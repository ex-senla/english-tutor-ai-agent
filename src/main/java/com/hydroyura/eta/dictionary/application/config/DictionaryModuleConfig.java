package com.hydroyura.eta.dictionary.application.config;

import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CheckWord;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.IncrementWordRepetitions;
import com.hydroyura.eta.dictionary.api.dictionary.ResetWordLearning;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordInDictionary;
import com.hydroyura.eta.dictionary.application.config.properties.WordInfoSpecificationProperties;
import com.hydroyura.eta.dictionary.application.config.properties.WordTranslationProperties;
import com.hydroyura.eta.dictionary.application.usecase.AddWordToDictionaryAttempt;
import com.hydroyura.eta.dictionary.application.usecase.AddWordToDictionaryUseCase;
import com.hydroyura.eta.dictionary.application.usecase.CheckWordUseCase;
import com.hydroyura.eta.dictionary.application.usecase.CreateDictionaryUseCase;
import com.hydroyura.eta.dictionary.application.usecase.FindWordsService;
import com.hydroyura.eta.dictionary.application.usecase.IncrementWordRepetitionsAttempt;
import com.hydroyura.eta.dictionary.application.usecase.IncrementWordRepetitionsUseCase;
import com.hydroyura.eta.dictionary.application.usecase.ResetWordLearningAttempt;
import com.hydroyura.eta.dictionary.application.usecase.ResetWordLearningUseCase;
import com.hydroyura.eta.dictionary.application.usecase.UpdateWordInDictionaryAttempt;
import com.hydroyura.eta.dictionary.application.usecase.UpdateWordInDictionaryUseCase;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.word.WordFactory;
import com.hydroyura.eta.dictionary.domain.word.WordInfoFactory;
import com.hydroyura.eta.dictionary.domain.word.WordInfoSpecifications;
import com.hydroyura.eta.dictionary.domain.word.WordSpecifications;
import com.hydroyura.eta.dictionary.domain.word.WordStatusEventRepository;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.regex.Pattern;

@Configuration
@EnableConfigurationProperties({WordInfoSpecificationProperties.class,
        WordTranslationProperties.class})
public class DictionaryModuleConfig {

    @Bean
    WordSpecifications wordSpecifications(WordInfoSpecificationProperties properties) {
        return new WordSpecifications(
                Pattern.compile(properties.getValueAllowedPattern()),
                properties.getValueMinLength(),
                properties.getValueMaxLength()
        );
    }

    @Bean
    WordInfoSpecifications wordInfoSpecifications(WordInfoSpecificationProperties properties) {
        return new WordInfoSpecifications(
                Pattern.compile(properties.getTranslationAllowedPattern()),
                properties.getTranslationMinLength(),
                properties.getTranslationMaxLength(),
                properties.getMinTranslations(),
                properties.getMaxTargetRepetitions()
        );
    }

    @Bean
    WordFactory wordFactory(WordSpecifications specifications) {
        return new WordFactory(specifications);
    }

    @Bean
    WordInfoFactory wordInfoFactory(WordInfoSpecifications specifications, WordInfoSpecificationProperties properties) {
        return new WordInfoFactory(specifications, properties.getDefaultTargetRepetitions());
    }

    @Bean
    AddWordToDictionaryAttempt addWordToDictionaryAttempt(DictionaryRepository repository,
            WordInfoFactory wordInfoFactory, WordFactory wordFactory,
            WordStatusEventRepository wordStatusEventRepository) {
        return new AddWordToDictionaryAttempt(repository, wordInfoFactory, wordFactory, wordStatusEventRepository);
    }

    @Bean
    AddWordToDictionary addWordToDictionary(AddWordToDictionaryAttempt attempt) {
        return new AddWordToDictionaryUseCase(attempt);
    }

    @Bean
    CheckWord checkWord(WordFactory wordFactory) {
        return new CheckWordUseCase(wordFactory);
    }

    @Bean
    CreateDictionary createDictionary(DictionaryRepository repository) {
        return new CreateDictionaryUseCase(repository);
    }

    @Bean
    FindWords findWords(DictionaryRepository repository) {
        return new FindWordsService(repository);
    }

    @Bean
    ResetWordLearningAttempt resetWordLearningAttempt(DictionaryRepository repository,
            WordStatusEventRepository wordStatusEventRepository) {
        return new ResetWordLearningAttempt(repository, wordStatusEventRepository);
    }

    @Bean
    ResetWordLearning resetWordLearning(ResetWordLearningAttempt attempt) {
        return new ResetWordLearningUseCase(attempt);
    }

    @Bean
    IncrementWordRepetitionsAttempt incrementWordRepetitionsAttempt(DictionaryRepository repository,
            WordStatusEventRepository wordStatusEventRepository) {
        return new IncrementWordRepetitionsAttempt(repository, wordStatusEventRepository);
    }

    @Bean
    IncrementWordRepetitions incrementWordRepetitions(IncrementWordRepetitionsAttempt attempt) {
        return new IncrementWordRepetitionsUseCase(attempt);
    }

    @Bean
    UpdateWordInDictionaryAttempt updateWordInDictionaryAttempt(DictionaryRepository repository) {
        return new UpdateWordInDictionaryAttempt(repository);
    }

    @Bean
    UpdateWordInDictionary updateWordInDictionary(UpdateWordInDictionaryAttempt attempt) {
        return new UpdateWordInDictionaryUseCase(attempt);
    }
}
