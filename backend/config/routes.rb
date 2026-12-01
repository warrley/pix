Rails.application.routes.draw do
  get "admin", to: redirect("/admin/index.html")

  # Define your application routes per the DSL in https://guides.rubyonrails.org/routing.html

  # Reveal health status on /up that returns 200 if the app boots with no exceptions, otherwise 500.
  # Can be used by load balancers and uptime monitors to verify that the app is live.
  get "up" => "rails/health#show", as: :rails_health_check
  get "api-docs", to: "documentation#index", as: :api_docs
  get "api-docs/openapi.yaml", to: "documentation#spec", as: :api_docs_spec, defaults: { format: :json }
  get "openapi.yaml", to: "documentation#spec", as: :openapi_spec, defaults: { format: :json }

  namespace :api do
    namespace :v1 do
      namespace :admin do
        get "overview", to: "dashboard#overview"
        get "users", to: "dashboard#users"
        get "transactions", to: "dashboard#transactions"
        get "transactions/:id", to: "dashboard#transaction_details"
        get "reports", to: "reports#show"
        get "audit_logs", to: "dashboard#audit_logs"

        resources :users, only: [ :show, :update ] do
          post :revoke_sessions, on: :member
        end
        resources :accounts, only: [] do
          member do
            put :block
            patch :block
            delete :block, action: :unblock
            patch :block_fraud
            patch :unblock_fraud
            patch :limit, to: "accounts#update_limit"
            patch :close
            patch :reopen
          end
        end
        get "accounts/:account_id/reports/statement", to: "account_statements#show"
        resources :refund_requests, only: [ :index ] do
          member do
            post :approve
            post :reject
          end
        end
        resources :fraud_reports, only: [ :index ] do
          member do
            patch :resolve
          end
        end
        resources :pix_keys, only: [ :index, :destroy ] do
          member do
            patch :unblock
            patch :suspend
          end
        end
      end
      resources :fraud_reports, only: [ :index, :create ]
      post "auth/token", to: "auth#create", as: :auth_token
      post "auth/signup", to: "auth#signup", as: :auth_signup
      delete "auth/token", to: "auth#destroy"
      resources :users, only: [ :create, :show, :update, :destroy ] do
        member do
          patch :password
        end
        resources :accounts, only: [ :index ]
      end
      get "users/:user_id/reports/transactions",
        to: "user_reports#transactions",
        as: :user_transactions_report,
        defaults: { format: :json }
      resources :accounts, only: [ :create, :show, :destroy ] do
        member do
          put :block, to: "account_security#block"
          patch :block, to: "account_security#block"
          delete :block, to: "account_security#unblock"
          patch :block_fraud, to: "account_security#block_fraud"
          patch :unblock_fraud, to: "account_security#unblock_fraud"
          get :limit, to: "account_limits#show"
          patch :limit, to: "account_limits#update"
        end
        resources :pix_keys, only: [ :create, :index ]
        resources :transfers, only: [ :index ], controller: "account_transfers"
        resources :scheduled_transfers, only: [ :create, :index ], controller: "scheduled_transfers"
        get "reports/statement", to: "account_reports#statement"
      end
      resources :pix_keys, only: [ :destroy ] do
        collection do
          get :lookup
        end
        member do
          patch :suspend
          patch :unblock
          patch :reassociate
        end
      end
      resources :transfers, only: [ :create, :show ] do
        member do
          post :cancel
          post :refund
        end
      end
      resources :scheduled_transfers, only: [ :destroy ], controller: "scheduled_transfers"
    end
  end

  # Defines the root path route ("/")
  # root "posts#index"
end
