package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotVideoProperties;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.account.AccountCbTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.account.BackCbAccountTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.account.OnboardingCbAccountTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.account.ProfileCbAccountTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.account.SubscriptionsCbAccountTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.account.SupportCbAccountTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.videos.VideosCbTransition;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.account.AccountView;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.OpenSupportThread;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ACCOUNT;

@Component
@RequiredArgsConstructor
public class AccountFlowRegistrar implements TransitionRegistrar {

    private final ChatTeacherResolver resolver;

    private final OpenSupportThread openSupportThread;

    private final FindSupportMessages findSupportMessages;

    private final ActiveMenuSupport activeMenuSupport;

    private final TeacherDirectory teacherDirectory;

    private final StudentQuery studentQuery;

    private final ChatbotVideoProperties chatbotVideoProperties;

    @Override
    public void register(StateMachine stateMachine) {
        var supportCbAccount = new SupportCbAccountTransition(resolver, openSupportThread, findSupportMessages);
        var subscriptionsCbAccount = new SubscriptionsCbAccountTransition();
        var onboardingCbAccount = new OnboardingCbAccountTransition();
        var backCbAccount = new BackCbAccountTransition(activeMenuSupport);
        var profileCbAccount = new ProfileCbAccountTransition(resolver, teacherDirectory, studentQuery);

        stateMachine.onCallback(ACCOUNT, Callbacks.ACCOUNT,
                new AccountCbTransition(supportCbAccount, subscriptionsCbAccount, onboardingCbAccount, backCbAccount,
                        profileCbAccount));
        stateMachine.onCallback(ACCOUNT, Callbacks.VIDEOS,
                new VideosCbTransition(chatbotVideoProperties, AccountView::onboardingReview));
    }
}
