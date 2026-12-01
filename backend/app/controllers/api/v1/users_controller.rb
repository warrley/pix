module Api
  module V1
    class UsersController < ApplicationController
      before_action :set_user, only: [ :show, :update, :destroy, :password ]
      before_action :authorize_operator!, only: :create
      before_action -> { require_api_scope!("users:admin") }, only: :create
      before_action -> { require_api_scope!("profile:read") }, only: :show
      before_action -> { require_api_scope!("profile:write") }, only: [ :update, :destroy, :password ]
      before_action -> { authorize_user!(@user) }, only: [ :show, :update, :destroy, :password ]

      rate_limit to: 10, within: 15.minutes, name: "password_change_by_user",
        by: -> { [ request.remote_ip, current_user&.id ] },
        with: -> { render json: { data: nil, error: { code: "rate_limited", message: "Too many attempts" } }, status: :too_many_requests },
        only: :password

      def show
        render_success(user_data(@user))
      end

      def create
        user = User.new(user_create_params)
        unless user.password.present?
          user.errors.add(:password, :blank)
          return render_error(user.errors.to_hash)
        end

        if user.save
          Security::AuditLogger.record(event: "user_created", actor: current_user, resource: user, request: request)
          render_success(user_data(user), status: :created)
        else
          render_error(user.errors.to_hash)
        end
      end

      def update
        if @user.update(user_update_params)
          Security::AuditLogger.record(event: "user_updated", actor: current_user, resource: @user, request: request)
          render_success(user_data(@user))
        else
          render_error(@user.errors.to_hash)
        end
      end

      def password
        current_password = params[:current_password].to_s
        new_password = params[:new_password].to_s

        if current_password.blank? || current_password.bytesize > 128 || !@user.authenticate_password(current_password)
          Security::AuditLogger.record(event: "password_change_rejected", actor: current_user, resource: @user, request: request)
          return render_error("Current password is incorrect", status: :unprocessable_content, code: "password.invalid_current")
        end

        if new_password.blank?
          return render_error({ new_password: [ "can't be blank" ] }, status: :unprocessable_content, code: "password.invalid")
        end

        if params.key?(:new_password_confirmation) && params[:new_password_confirmation].to_s != new_password
          return render_error("Password confirmation does not match", status: :unprocessable_content, code: "password.confirmation_mismatch")
        end

        if new_password == current_password
          return render_error("New password must be different from current password", status: :unprocessable_content, code: "password.unchanged")
        end

        raw_token = nil
        access_token = nil
        ActiveRecord::Base.transaction do
          unless @user.update(password: new_password)
            raise ActiveRecord::Rollback
          end

          raw_token, access_token = ApiAccessToken.issue!(user: @user, scopes: current_api_token.scopes)
        end

        unless access_token
          return render_error(@user.errors.to_hash, status: :unprocessable_content, code: "password.invalid")
        end

        Security::AuditLogger.record(event: "password_changed", actor: current_user, resource: @user, request: request)
        response.headers["Cache-Control"] = "no-store"
        response.headers["Pragma"] = "no-cache"
        render_success({
          access_token: raw_token,
          token_type: "Bearer",
          expires_at: access_token.expires_at.iso8601,
          scopes: access_token.scopes,
          user: user_data(@user)
        })
      end

      def destroy
        if @user.destroy # because the accounts linked
          head :no_content
        else
          render_error(@user.errors.to_hash)
        end
      end

      private

      def set_user
        @user = User.find(params[:id])
      end

      def user_create_params
        permitted = params.require(:user).permit(:name, :email, :doc_id, :phone)
        permitted[:password] = params[:user][:password] if params[:user].key?(:password)
        permitted
      end

      def user_update_params
        params.require(:user).permit(:name, :email, :doc_id, :phone)
      end

      def user_data(user)
        user.as_json(only: %i[id name email phone created_at updated_at])
      end
    end
  end
end
